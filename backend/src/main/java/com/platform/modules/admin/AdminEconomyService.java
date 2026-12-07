package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminEconomyDtos.*;
import com.platform.modules.billing.CoinPackageRepository;
import com.platform.modules.billing.entity.CoinPackage;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.coins.CoinService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Administração de economia: preços de planos, pacotes de moedas e concessões manuais. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminEconomyService {

    private final PlanRepository planRepository;
    private final CoinPackageRepository coinPackageRepository;
    private final UserRepository userRepository;
    private final UserProgressRepository userProgressRepository;
    private final CoinService coinService;
    private final SettingsService settingsService;

    // ── Planos ──────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<PlanAdminResponse> listPlans() {
        return planRepository.findAll().stream()
            .sorted((a, b) -> a.getPrice().compareTo(b.getPrice()))
            .map(p -> new PlanAdminResponse(p.getId(), p.getName(), p.getPrice(), p.getBillingCycle(), p.isActive()))
            .toList();
    }

    @Transactional
    public PlanAdminResponse updatePlan(String id, UpdatePlanRequest req) {
        Plan plan = planRepository.findById(id).orElseThrow(() -> BusinessException.notFound("Plano"));
        if (req.name() != null && !req.name().isBlank()) plan.setName(req.name().trim());
        if (req.price() != null) {
            if (req.price().signum() < 0) throw BusinessException.badRequest("Preço não pode ser negativo");
            plan.setPrice(req.price());
        }
        if (req.active() != null) plan.setActive(req.active());
        planRepository.save(plan);
        log.info("event=admin_plan_updated planId={}", id);
        return new PlanAdminResponse(plan.getId(), plan.getName(), plan.getPrice(), plan.getBillingCycle(), plan.isActive());
    }

    // ── Pacotes de moedas ─────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<CoinPackageAdminResponse> listCoinPackages() {
        return coinPackageRepository.findAllByOrderByPositionAsc().stream()
            .map(this::toPackResponse)
            .toList();
    }

    @Transactional
    public CoinPackageAdminResponse updateCoinPackage(UUID id, UpdateCoinPackageRequest req) {
        CoinPackage pkg = coinPackageRepository.findById(id)
            .orElseThrow(() -> BusinessException.notFound("Pacote de moedas"));
        if (req.name() != null && !req.name().isBlank()) pkg.setName(req.name().trim());
        if (req.coins() != null) {
            if (req.coins() < 0) throw BusinessException.badRequest("Moedas não pode ser negativo");
            pkg.setCoins(req.coins());
        }
        if (req.bonus() != null) {
            if (req.bonus() < 0) throw BusinessException.badRequest("Bônus não pode ser negativo");
            pkg.setBonus(req.bonus());
        }
        if (req.price() != null) {
            if (req.price().signum() < 0) throw BusinessException.badRequest("Preço não pode ser negativo");
            pkg.setPrice(req.price());
        }
        if (req.active() != null) pkg.setActive(req.active());
        if (req.position() != null) pkg.setPosition(req.position());
        coinPackageRepository.save(pkg);
        log.info("event=admin_coin_pack_updated code={}", pkg.getCode());
        return toPackResponse(pkg);
    }

    private CoinPackageAdminResponse toPackResponse(CoinPackage p) {
        return new CoinPackageAdminResponse(
            p.getPackageId().toString(), p.getCode(), p.getName(),
            p.getCoins(), p.getBonus(), p.getPrice(), p.isActive(), p.getPosition());
    }

    // ── Concessão manual (moedas/vidas) ────────────────────────────────────────────

    @Transactional
    public GrantResponse grant(GrantRequest req, String adminBy) {
        User user = userRepository.findByEmail(req.email().trim())
            .orElseThrow(() -> BusinessException.notFound("Usuário"));
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());

        if (req.coins() != null && req.coins() != 0) {
            String ref = "admin_grant:" + (adminBy != null ? adminBy : "?");
            if (req.coins() > 0) {
                coinService.credit(progress, req.coins(), CoinService.TYPE_ADMIN_ADJUST, ref);
            } else {
                coinService.debit(progress, -req.coins(), CoinService.TYPE_ADMIN_ADJUST, ref);
            }
        }

        if (req.lives() != null) {
            int max = settingsService.getInt(SettingKeys.HEARTS_MAX, 5);
            int lives = Math.max(0, Math.min(req.lives(), max));
            progress.setLives(lives);
            if (lives >= max) progress.setHeartsResetAt(null); // cheio: sem janela de recarga
        }

        userProgressRepository.save(progress);
        log.info("event=admin_grant email={} coins={} lives={} by={}",
            req.email(), req.coins(), req.lives(), adminBy);
        return new GrantResponse(user.getEmail(), progress.getCoins(), progress.getLives());
    }
}
