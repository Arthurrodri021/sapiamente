package com.platform.modules.powerup;

import com.platform.modules.powerup.dto.PowerUpGrantDto;
import com.platform.modules.powerup.dto.PowerUpPrize;
import com.platform.modules.powerup.dto.PowerUpItemDto;
import com.platform.modules.powerup.dto.TrilhaProgressDto;
import com.platform.modules.powerup.entity.PowerUp;
import com.platform.modules.powerup.entity.PowerUpGrant;
import com.platform.modules.powerup.entity.UserPowerUp;
import com.platform.modules.powerup.entity.UserTrilhaLevel;
import com.platform.modules.powerup.repository.PowerUpGrantRepository;
import com.platform.modules.powerup.repository.PowerUpRepository;
import com.platform.modules.powerup.repository.UserPowerUpRepository;
import com.platform.modules.powerup.repository.UserTrilhaLevelRepository;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * Gamificação da Trilha: avança os níveis (global + por trilha) a cada acerto e, ao subir de nível
 * POR TRILHA, sorteia um power-up (splash de comemoração). Suporta o "dobrar via AD" (Free) / dobro
 * automático (Premium) e o inventário acumulável compartilhado entre trilhas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PowerUpService {

    /** Quantidade base concedida por level-up (antes de dobrar). */
    private static final int BASE_QUANTITY = 1;

    private final PowerUpRepository powerUpRepository;
    private final UserPowerUpRepository userPowerUpRepository;
    private final UserTrilhaLevelRepository trilhaLevelRepository;
    private final PowerUpGrantRepository grantRepository;
    private final UserProgressRepository userProgressRepository;
    private final UserRepository userRepository;

    /** Resultado de um acerto: progresso da trilha + eventual power-up concedido (null se não subiu). */
    public record LevelUpOutcome(TrilhaProgressDto progress, PowerUpGrantDto grant) {}

    /**
     * Processa um acerto na trilha: incrementa o nível global e o da trilha; se o da trilha subir,
     * sorteia e concede um power-up.
     */
    @Transactional
    public LevelUpOutcome onCorrectAnswer(User user, UserProgress progress, String trilhaKey, boolean premium) {
        UUID userId = user.getId();
        advanceGlobal(progress);

        UserTrilhaLevel t = trilhaLevelRepository.findByUserIdAndTrilhaKey(userId, trilhaKey)
            .orElseGet(() -> new UserTrilhaLevel(userId, trilhaKey));
        t.setCorrectCount(t.getCorrectCount() + 1);
        boolean leveled = false;
        int required = TrilhaLevelCurve.requiredForLevel(t.getLevel());
        if (t.getCorrectCount() >= required) {
            t.setCorrectCount(t.getCorrectCount() - required);
            t.setLevel(t.getLevel() + 1);
            leveled = true;
        }
        t.setUpdatedAt(Instant.now());
        trilhaLevelRepository.save(t);

        PowerUpGrantDto grant = leveled ? grantRandom(userId, trilhaKey, t.getLevel(), premium) : null;
        TrilhaProgressDto prog = new TrilhaProgressDto(
            t.getLevel(), t.getCorrectCount(), TrilhaLevelCurve.requiredForLevel(t.getLevel()),
            leveled, progress.getTrilhaLevel());
        return new LevelUpOutcome(prog, grant);
    }

    /** Progresso atual da trilha (sem mutação) — usado para atualizar o HUD após uma resposta errada. */
    @Transactional(readOnly = true)
    public TrilhaProgressDto currentTrilhaProgress(UUID userId, String trilhaKey, int globalLevel) {
        UserTrilhaLevel t = trilhaLevelRepository.findByUserIdAndTrilhaKey(userId, trilhaKey).orElse(null);
        int level = t != null ? t.getLevel() : 1;
        int correct = t != null ? t.getCorrectCount() : 0;
        return new TrilhaProgressDto(level, correct, TrilhaLevelCurve.requiredForLevel(level), false, globalLevel);
    }

    /** Nível global da Trilha (só rastreio para ranking futuro; não concede power-up). */
    private void advanceGlobal(UserProgress progress) {
        progress.setTrilhaCorrect(progress.getTrilhaCorrect() + 1);
        int req = TrilhaLevelCurve.requiredForLevel(progress.getTrilhaLevel());
        if (progress.getTrilhaCorrect() >= req) {
            progress.setTrilhaCorrect(progress.getTrilhaCorrect() - req);
            progress.setTrilhaLevel(progress.getTrilhaLevel() + 1);
        }
        userProgressRepository.save(progress);
    }

    private PowerUpGrantDto grantRandom(UUID userId, String trilhaKey, int level, boolean premium) {
        PowerUp p = draw(premium);
        if (p == null) return null;

        boolean premiumAutoDoubled = premium;
        int qty = premiumAutoDoubled ? BASE_QUANTITY * 2 : BASE_QUANTITY;
        addToInventory(userId, p.getCode(), qty);

        PowerUpGrant g = new PowerUpGrant();
        g.setId(UUID.randomUUID());
        g.setUserId(userId);
        g.setPowerUpCode(p.getCode());
        g.setBaseQuantity(BASE_QUANTITY);
        g.setDoubled(premiumAutoDoubled);
        g.setTrilhaKey(trilhaKey);
        g.setTrilhaLevel(level);
        g.setCreatedAt(Instant.now());
        grantRepository.save(g);

        log.info("event=powerup_granted user_id={} code={} trilha={} level={} qty={} premium={}",
            userId, p.getCode(), trilhaKey, level, qty, premium);
        return new PowerUpGrantDto(g.getId().toString(), p.getCode(), p.getName(), p.getDescription(),
            p.getIcon(), p.getRarity(), qty, !premiumAutoDoubled, premiumAutoDoubled);
    }

    /** Há algum power-up sorteável para o plano (catálogo ativo com peso > 0)? */
    @Transactional(readOnly = true)
    public boolean hasDrawablePowerUp(boolean premium) {
        return draw(premium) != null;
    }

    /**
     * Sorteia e concede 1 power-up como prêmio (calendário diário). Vazio se o catálogo não tem
     * nada sorteável para o plano (quem chama dá moedas no lugar).
     */
    @Transactional
    public Optional<PowerUpPrize> grantForReward(UUID userId, boolean premium) {
        PowerUp p = draw(premium);
        if (p == null) return Optional.empty();
        addToInventory(userId, p.getCode(), BASE_QUANTITY);
        log.info("event=powerup_granted user_id={} code={} source=daily_reward qty={}", userId, p.getCode(), BASE_QUANTITY);
        return Optional.of(new PowerUpPrize(p.getCode(), p.getName(), p.getDescription(), p.getIcon(),
            p.getRarity(), BASE_QUANTITY));
    }

    /** Sorteio ponderado pelos pesos; exclui power-ups {@code freeOnly} para Premium. */
    private PowerUp draw(boolean premium) {
        List<PowerUp> pool = powerUpRepository.findByActiveTrueOrderByPositionAsc().stream()
            .filter(p -> !(premium && p.isFreeOnly()))
            .filter(p -> p.getWeight() > 0)
            .toList();
        if (pool.isEmpty()) return null;
        int total = pool.stream().mapToInt(PowerUp::getWeight).sum();
        int r = ThreadLocalRandom.current().nextInt(total);
        int acc = 0;
        for (PowerUp p : pool) {
            acc += p.getWeight();
            if (r < acc) return p;
        }
        return pool.get(pool.size() - 1);
    }

    /**
     * Dobra a concessão (Free assistiu AD). Idempotente: se já dobrada, não credita de novo.
     * Premium já vem dobrado na concessão, então aqui é no-op.
     */
    @Transactional
    public PowerUpGrantDto doubleGrant(UUID userId, UUID grantId) {
        PowerUpGrant g = grantRepository.findById(grantId)
            .filter(x -> x.getUserId().equals(userId))
            .orElseThrow(() -> BusinessException.notFound("Concessão de power-up"));
        if (!g.isDoubled()) {
            g.setDoubled(true);
            grantRepository.save(g);
            addToInventory(userId, g.getPowerUpCode(), g.getBaseQuantity());
            log.info("event=powerup_doubled user_id={} code={} grant={}", userId, g.getPowerUpCode(), grantId);
        }
        PowerUp p = powerUpRepository.findById(g.getPowerUpCode()).orElse(null);
        return new PowerUpGrantDto(g.getId().toString(), g.getPowerUpCode(),
            p != null ? p.getName() : g.getPowerUpCode(), p != null ? p.getDescription() : null,
            p != null ? p.getIcon() : null, p != null ? p.getRarity() : "COMMON",
            g.getBaseQuantity() * 2, false, false);
    }

    // ── Wrappers por e-mail (usados pelo controller) ──────────────────────────
    @Transactional(readOnly = true)
    public List<PowerUpItemDto> inventory(String email) {
        return inventory(resolveUserId(email));
    }

    @Transactional
    public PowerUpGrantDto doubleGrant(String email, UUID grantId) {
        return doubleGrant(resolveUserId(email), grantId);
    }

    private UUID resolveUserId(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário")).getId();
    }

    /** Inventário do usuário: todos os power-ups ativos com a quantidade que ele possui. */
    @Transactional(readOnly = true)
    public List<PowerUpItemDto> inventory(UUID userId) {
        Map<String, Integer> qty = userPowerUpRepository.findByUserId(userId).stream()
            .collect(Collectors.toMap(UserPowerUp::getPowerUpCode, UserPowerUp::getQuantity));
        return powerUpRepository.findByActiveTrueOrderByPositionAsc().stream()
            .map(p -> new PowerUpItemDto(p.getCode(), p.getName(), p.getDescription(), p.getIcon(),
                p.getRarity(), qty.getOrDefault(p.getCode(), 0)))
            .toList();
    }

    /** Consome 1 unidade do power-up (402/400 se não houver). Retorna a quantidade restante. */
    @Transactional
    public int consume(UUID userId, String code) {
        UserPowerUp inv = userPowerUpRepository.findByUserIdAndPowerUpCode(userId, code)
            .filter(i -> i.getQuantity() > 0)
            .orElseThrow(() -> BusinessException.badRequest("Você não tem esse power-up disponível."));
        inv.setQuantity(inv.getQuantity() - 1);
        userPowerUpRepository.save(inv);
        return inv.getQuantity();
    }

    private void addToInventory(UUID userId, String code, int qty) {
        UserPowerUp inv = userPowerUpRepository.findByUserIdAndPowerUpCode(userId, code)
            .orElseGet(() -> new UserPowerUp(userId, code, 0));
        inv.setQuantity(inv.getQuantity() + qty);
        userPowerUpRepository.save(inv);
    }
}
