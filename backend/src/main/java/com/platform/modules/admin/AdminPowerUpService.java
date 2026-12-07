package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminPowerUpDtos.*;
import com.platform.modules.powerup.entity.PowerUp;
import com.platform.modules.powerup.repository.PowerUpRepository;
import com.platform.shared.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/** Administração do catálogo de power-ups da Trilha (somente ADMIN). */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminPowerUpService {

    private static final Set<String> RARITIES = Set.of("COMMON", "RARE", "EPIC");

    private final PowerUpRepository powerUpRepository;

    @Transactional(readOnly = true)
    public List<PowerUpResponse> list() {
        return powerUpRepository.findAll().stream()
            .sorted((a, b) -> Integer.compare(a.getPosition(), b.getPosition()))
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public PowerUpResponse create(CreatePowerUpRequest req) {
        String code = normalizeCode(req.code());
        if (powerUpRepository.existsById(code)) {
            throw BusinessException.conflict("Já existe um power-up com o código " + code);
        }
        PowerUp p = new PowerUp();
        p.setCode(code);
        apply(p, req.name(), req.description(), req.icon(), req.rarity(), req.weight(),
            req.freeOnly(), req.active(), req.position());
        powerUpRepository.save(p);
        log.info("event=admin_powerup_created code={}", code);
        return toResponse(p);
    }

    @Transactional
    public PowerUpResponse update(String code, UpdatePowerUpRequest req) {
        PowerUp p = powerUpRepository.findById(normalizeCode(code))
            .orElseThrow(() -> BusinessException.notFound("Power-up"));
        apply(p, req.name(), req.description(), req.icon(), req.rarity(), req.weight(),
            req.freeOnly(), req.active(), req.position());
        powerUpRepository.save(p);
        log.info("event=admin_powerup_updated code={}", p.getCode());
        return toResponse(p);
    }

    @Transactional
    public void delete(String code) {
        PowerUp p = powerUpRepository.findById(normalizeCode(code))
            .orElseThrow(() -> BusinessException.notFound("Power-up"));
        powerUpRepository.delete(p);
        log.info("event=admin_powerup_deleted code={}", p.getCode());
    }

    @Transactional
    public PowerUpResponse setActive(String code, boolean active) {
        PowerUp p = powerUpRepository.findById(normalizeCode(code))
            .orElseThrow(() -> BusinessException.notFound("Power-up"));
        p.setActive(active);
        powerUpRepository.save(p);
        log.info("event=admin_powerup_active_changed code={} active={}", p.getCode(), active);
        return toResponse(p);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private void apply(PowerUp p, String name, String description, String icon, String rarity,
                       int weight, Boolean freeOnly, Boolean active, int position) {
        p.setName(name.trim());
        p.setDescription(blankToNull(description));
        p.setIcon(blankToNull(icon));
        p.setRarity(validateRarity(rarity));
        p.setWeight(weight);
        p.setFreeOnly(Boolean.TRUE.equals(freeOnly));
        p.setActive(active == null || active);
        p.setPosition(position);
    }

    private String normalizeCode(String code) {
        return code == null ? "" : code.trim().toLowerCase();
    }

    private String validateRarity(String rarity) {
        String value = rarity == null ? "COMMON" : rarity.trim().toUpperCase();
        if (!RARITIES.contains(value)) {
            throw BusinessException.badRequest("Raridade inválida. Use COMMON, RARE ou EPIC.");
        }
        return value;
    }

    private String blankToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private PowerUpResponse toResponse(PowerUp p) {
        return new PowerUpResponse(p.getCode(), p.getName(), p.getDescription(), p.getIcon(),
            p.getRarity(), p.getWeight(), p.isFreeOnly(), p.isActive(), p.getPosition());
    }
}
