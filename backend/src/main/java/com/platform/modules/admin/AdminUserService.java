package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminUserDtos.*;
import com.platform.modules.auth.RefreshTokenService;
import com.platform.modules.billing.SubscriptionRepository;
import com.platform.modules.billing.entity.Subscription;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.platformaccess.UserPlatformAccess;
import com.platform.modules.platformaccess.UserPlatformAccessRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Administração de usuários (somente ADMIN): listagem e alteração manual de plano. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

    /** Teto de segurança da listagem (admin-only). Acima disso, a lista é truncada e logada. */
    private static final int MAX_USERS = 500;
    private static final ZoneId BR_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final String PROVIDER_ADMIN = "ADMIN";

    private final UserRepository userRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final PlanRepository planRepository;
    private final RefreshTokenService refreshTokenService;
    private final UserPlatformAccessRepository platformAccessRepository;

    // ── Listagem ────────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<UserAdminResponse> listUsers() {
        long total = userRepository.count();
        if (total > MAX_USERS) {
            log.warn("event=admin_users_truncated total={} cap={}", total, MAX_USERS);
        }
        Map<String, Plan> plansById = planRepository.findAll().stream()
            .collect(Collectors.toMap(Plan::getId, Function.identity()));

        List<User> users = userRepository
            .findAll(PageRequest.of(0, MAX_USERS, Sort.by(Sort.Direction.DESC, "createdAt")))
            .getContent();
        Map<UUID, List<UserPlatformAccess>> accessByUser = platformAccessByUser(
            users.stream().map(User::getId).toList());

        return users.stream()
            .map(user -> toResponse(user, plansById, accessByUser.getOrDefault(user.getId(), List.of())))
            .toList();
    }

    /** Acessos por plataforma, agrupados por usuário e ordenados do mais recente ao mais antigo. */
    private Map<UUID, List<UserPlatformAccess>> platformAccessByUser(List<UUID> userIds) {
        if (userIds.isEmpty()) return Map.of();
        return platformAccessRepository.findByUserIdIn(userIds).stream()
            .sorted(java.util.Comparator.comparing(UserPlatformAccess::getLastSeenAt).reversed())
            .collect(Collectors.groupingBy(UserPlatformAccess::getUserId));
    }

    private UserAdminResponse toResponse(User user, Map<String, Plan> plansById) {
        return toResponse(user, plansById,
            platformAccessByUser(List.of(user.getId())).getOrDefault(user.getId(), List.of()));
    }

    private UserAdminResponse toResponse(User user, Map<String, Plan> plansById, List<UserPlatformAccess> access) {
        Subscription recent = subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(user.getId()).orElse(null);
        // Só a assinatura em vigor (ACTIVE/PAST_DUE, não vencida) confere plano. Cancelada,
        // encerrada pelo admin (INACTIVE) ou expirada equivale a free — consistente com o
        // PlanResolverService e com o que o próprio usuário vê na tela dele.
        Subscription latest = (recent != null && recent.isCurrent()) ? recent : null;

        String plan = latest != null ? latest.getPlanId() : PlanResolverService.FREE_PLAN_ID;
        String status = resolveStatus(user, recent);

        boolean paid = latest != null && !PlanResolverService.FREE_PLAN_ID.equals(latest.getPlanId());

        // Último pagamento: derivado da assinatura paga mais recente (não há tabela de pagamentos ainda).
        LocalDate payDate = null;
        java.math.BigDecimal payValue = null;
        if (paid) {
            payDate = LocalDate.ofInstant(latest.getStartedAt(), BR_ZONE);
            Plan p = plansById.get(latest.getPlanId());
            if (p != null) payValue = p.getPrice();
        }

        // Expiração: data de fim da assinatura vigente; nula quando free ou sem expiração (concessão manual).
        LocalDate expiresDate = (paid && latest.getExpiresAt() != null)
            ? LocalDate.ofInstant(latest.getExpiresAt(), BR_ZONE)
            : null;

        UserPlatformAccess last = access.isEmpty() ? null : access.get(0);
        return new UserAdminResponse(
            user.getId().toString(), user.getName(), user.getEmail(), plan, status, payDate, payValue, expiresDate,
            last != null ? last.getPlatform().name() : null,
            last != null ? last.getLastSeenAt() : null,
            access.stream().map(a -> a.getPlatform().name()).toList(),
            user.getCreatedAt(),
            user.getSignupSource(), user.getSignupMedium(), user.getSignupCampaign(), user.getSignupReferrer());
    }

    /**
     * Status exibido no painel. A suspensão da conta ({@code user.status = INACTIVE}) tem
     * precedência; do contrário, o status deriva da assinatura mais recente:
     * {@code CANCELLED} só aparece quando houve cancelamento REAL (usuário ou gateway);
     * assinatura encerrada pelo admin ({@code INACTIVE}) ou vencida ({@code EXPIRED}) apenas
     * devolve o usuário ao plano free com a conta ativa.
     */
    private String resolveStatus(User user, Subscription recent) {
        if (!"ACTIVE".equals(user.getStatus())) {
            return "INACTIVE"; // conta suspensa tem precedência sobre o status da assinatura
        }
        if (recent == null || recent.isExpired()) {
            return "ACTIVE";
        }
        return switch (recent.getStatus()) {
            case "PAST_DUE" -> "PENDING";
            case "CANCELLED" -> "CANCELLED";
            default -> "ACTIVE"; // ACTIVE, INACTIVE (encerrada pelo admin), EXPIRED
        };
    }

    // ── Alteração manual de plano ──────────────────────────────────────────────────

    /**
     * Troca o plano do usuário manualmente (sem cobrança):
     * {@code free} encerra as assinaturas em vigor (status INACTIVE, não CANCELLED); um plano pago cria/ativa uma assinatura
     * provider {@code ADMIN} (sem expiração). O motivo fica registrado no log de auditoria.
     */
    @Transactional
    public UserAdminResponse changePlan(String userId, ChangePlanRequest req, String adminBy) {
        User user = userRepository.findById(parseId(userId))
            .orElseThrow(() -> BusinessException.notFound("Usuário"));

        String targetPlan = req.plan().trim();
        boolean toFree = PlanResolverService.FREE_PLAN_ID.equals(targetPlan);
        if (!toFree && planRepository.findById(targetPlan).isEmpty()) {
            throw BusinessException.badRequest("Plano inválido: " + targetPlan);
        }

        // Cortesia: expiração opcional (fim do dia informado, fuso BR). Rejeita datas no passado.
        Instant expiresAt = null;
        if (!toFree && req.expiresAt() != null) {
            expiresAt = req.expiresAt().atTime(LocalTime.MAX).atZone(BR_ZONE).toInstant();
            if (expiresAt.isBefore(Instant.now())) {
                throw BusinessException.badRequest("Data de expiração não pode estar no passado");
            }
        }

        // Encerra TODAS as assinaturas em vigor (não só a mais recente): uma ACTIVE antiga
        // esquecida faria o PlanResolverService continuar devolvendo Premium ao usuário.
        // Status INACTIVE = encerrada pelo admin; CANCELLED fica reservado ao cancelamento
        // real da assinatura (pelo usuário ou pelo gateway).
        List<Subscription> current = subscriptionRepository
            .findByUserIdAndStatusIn(user.getId(), List.of("ACTIVE", "PAST_DUE"));
        String fromPlan = current.stream()
            .filter(Subscription::isCurrent)
            .max(java.util.Comparator.comparing(Subscription::getCreatedAt))
            .map(Subscription::getPlanId)
            .orElse(PlanResolverService.FREE_PLAN_ID);

        for (Subscription s : current) {
            if (s.getProviderSubscriptionId() != null && !PROVIDER_ADMIN.equals(s.getProvider())) {
                // Assinatura paga no gateway: o admin só revoga o acesso aqui; a cobrança
                // recorrente precisa ser encerrada no painel do gateway.
                log.warn("event=admin_plan_change_gateway_subscription userId={} provider={} providerSubscriptionId={}",
                    user.getId(), s.getProvider(), s.getProviderSubscriptionId());
            }
            s.setStatus("INACTIVE");
            subscriptionRepository.save(s);
        }

        // Plano pago: nova assinatura ACTIVE manual (mais recente => vence no PlanResolver).
        if (!toFree) {
            Subscription manual = Subscription.builder()
                .user(user)
                .planId(targetPlan)
                .provider(PROVIDER_ADMIN)
                .status("ACTIVE")
                .startedAt(Instant.now())
                .expiresAt(expiresAt)
                .build();
            subscriptionRepository.save(manual);
        }

        log.info("event=admin_plan_changed userId={} email={} from={} to={} expiresAt={} by={} reason=\"{}\"",
            user.getId(), user.getEmail(), fromPlan, targetPlan, expiresAt, adminBy, req.reason().trim());

        return toResponse(user, allPlansById());
    }

    // ── Alteração de status da conta ────────────────────────────────────────────────

    /**
     * Suspende ou reativa a conta ({@code ACTIVE | INACTIVE}). Ao suspender, revoga os
     * refresh tokens do usuário (corta a renovação de sessão); o login passa a ser bloqueado
     * enquanto a conta estiver {@code INACTIVE}.
     */
    @Transactional
    public UserAdminResponse changeStatus(String userId, ChangeStatusRequest req, String adminBy) {
        User user = userRepository.findById(parseId(userId))
            .orElseThrow(() -> BusinessException.notFound("Usuário"));

        String target = req.status() == null ? "" : req.status().trim().toUpperCase();
        if (!"ACTIVE".equals(target) && !"INACTIVE".equals(target)) {
            throw BusinessException.badRequest("Status inválido: " + req.status());
        }

        user.setStatus(target);
        userRepository.save(user);

        if ("INACTIVE".equals(target)) {
            refreshTokenService.revokeAllForUser(user);
        }

        log.info("event=admin_user_status_changed userId={} email={} status={} by={} reason=\"{}\"",
            user.getId(), user.getEmail(), target, adminBy, req.reason() == null ? "" : req.reason().trim());

        return toResponse(user, allPlansById());
    }

    private UUID parseId(String userId) {
        try {
            return UUID.fromString(userId);
        } catch (IllegalArgumentException e) {
            throw BusinessException.notFound("Usuário");
        }
    }

    private Map<String, Plan> allPlansById() {
        return planRepository.findAll().stream()
            .collect(Collectors.toMap(Plan::getId, Function.identity()));
    }
}
