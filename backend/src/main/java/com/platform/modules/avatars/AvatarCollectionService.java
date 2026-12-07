package com.platform.modules.avatars;

import com.platform.modules.avatars.AvatarCatalog.AvatarDef;
import com.platform.modules.avatars.AvatarCatalog.Category;
import com.platform.modules.avatars.dto.AvatarCollectionResponse;
import com.platform.modules.avatars.dto.AvatarCollectionResponse.AvatarItem;
import com.platform.modules.avatars.dto.AvatarPrize;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Coleção de ícones do aluno: quais estão liberados (os iniciais + os ganhos) e a concessão de um
 * ícone novo como prêmio diário — sazonal se houver época ativa com ícone ainda não ganho, senão um
 * animal ainda não ganho.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AvatarCollectionService {

    private final UserAvatarUnlockRepository unlockRepository;
    private final UserRepository userRepository;
    private final SettingsService settingsService;

    @Transactional(readOnly = true)
    public AvatarCollectionResponse getCollection(String email) {
        return getCollection(findUser(email).getId(), LocalDate.now(settingsService.getZone()));
    }

    AvatarCollectionResponse getCollection(UUID userId, LocalDate today) {
        Map<String, UserAvatarUnlock> owned = unlockRepository.findByUserId(userId).stream()
            .collect(Collectors.toMap(UserAvatarUnlock::getAvatarId, Function.identity(), (a, b) -> a));
        Optional<AvatarSeason> current = AvatarSeason.activeOn(today);

        List<AvatarItem> items = AvatarCatalog.ALL.stream().map(def -> {
            UserAvatarUnlock unlock = owned.get(def.id());
            boolean unlocked = def.isStarter() || unlock != null;
            boolean inSeason = def.season() != null && def.season().isActiveOn(today);
            return new AvatarItem(def.id(), def.label(), def.category().name(),
                def.season() != null ? def.season().name() : null,
                def.season() != null ? def.season().label() : null,
                inSeason, unlocked,
                unlock != null ? unlock.getUnlockedAt().toString() : null,
                unlocked ? null : howToUnlock(def, inSeason));
        }).toList();

        int unlockedCount = (int) items.stream().filter(AvatarItem::unlocked).count();
        return new AvatarCollectionResponse(items, unlockedCount, items.size(),
            current.map(Enum::name).orElse(null), current.map(AvatarSeason::label).orElse(null));
    }

    /** O ícone pode ser usado como foto: é inicial ou já foi ganho. Id fora do catálogo = false. */
    @Transactional(readOnly = true)
    public boolean isUsable(UUID userId, String avatarId) {
        return AvatarCatalog.find(avatarId)
            .map(def -> def.isStarter() || unlockRepository.existsByUserIdAndAvatarId(userId, def.id()))
            .orElse(false);
    }

    /**
     * Prévia do ícone do prêmio diário para a tira do calendário: o rótulo da época quando há ícone
     * sazonal a ganhar ("Natal"), "" quando só há animais, vazio quando o aluno já tem todos.
     */
    @Transactional(readOnly = true)
    public Optional<String> rewardPreview(UUID userId, LocalDate today) {
        List<AvatarDef> candidates = rewardCandidates(userId, today);
        if (candidates.isEmpty()) return Optional.empty();
        AvatarSeason season = candidates.get(0).season();
        return Optional.of(season != null ? season.label() : "");
    }

    /** Concede um ícone ainda não ganho (prêmio diário). Vazio se o aluno já tem todos. */
    @Transactional
    public Optional<AvatarPrize> grantForReward(UUID userId, LocalDate today) {
        List<AvatarDef> candidates = rewardCandidates(userId, today);
        if (candidates.isEmpty()) return Optional.empty();
        AvatarDef def = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
        unlockRepository.save(UserAvatarUnlock.builder()
            .userId(userId).avatarId(def.id()).source(UserAvatarUnlock.SOURCE_DAILY_REWARD).build());
        log.info("event=avatar_unlocked user_id={} avatar={} source={}", userId, def.id(),
            UserAvatarUnlock.SOURCE_DAILY_REWARD);
        return Optional.of(new AvatarPrize(def.id(), def.label(),
            def.season() != null ? def.season().label() : null));
    }

    /** Sazonais da época ativa ainda não ganhos têm prioridade; senão, animais ainda não ganhos. */
    private List<AvatarDef> rewardCandidates(UUID userId, LocalDate today) {
        var owned = unlockRepository.findByUserId(userId).stream()
            .map(UserAvatarUnlock::getAvatarId).collect(Collectors.toSet());
        List<AvatarDef> seasonal = AvatarCatalog.ALL.stream()
            .filter(d -> d.category() == Category.SEASONAL && d.season().isActiveOn(today))
            .filter(d -> !owned.contains(d.id()))
            .toList();
        if (!seasonal.isEmpty()) return seasonal;
        return AvatarCatalog.ALL.stream()
            .filter(d -> d.category() == Category.ANIMAL && !owned.contains(d.id()))
            .toList();
    }

    private static String howToUnlock(AvatarDef def, boolean inSeason) {
        if (def.category() == Category.SEASONAL) {
            return inSeason
                ? def.season().label() + " · ganhe no prêmio de quarta-feira, só neste período"
                : def.season().label() + " · " + def.season().availability().toLowerCase()
                    .replaceFirst("^disponível", "volta");
        }
        return "Ganhe no prêmio diário de quarta-feira";
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));
    }
}
