package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminUserDtos.ChangePlanRequest;
import com.platform.modules.admin.dto.AdminUserDtos.ChangeStatusRequest;
import com.platform.modules.admin.dto.AdminUserDtos.UserAdminResponse;
import com.platform.modules.auth.RefreshTokenService;
import com.platform.modules.billing.SubscriptionRepository;
import com.platform.modules.billing.entity.Subscription;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.platformaccess.ClientPlatform;
import com.platform.modules.platformaccess.UserPlatformAccess;
import com.platform.modules.platformaccess.UserPlatformAccessRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    @Mock UserRepository userRepository;
    @Mock SubscriptionRepository subscriptionRepository;
    @Mock PlanRepository planRepository;
    @Mock RefreshTokenService refreshTokenService;
    @Mock UserPlatformAccessRepository platformAccessRepository;
    @InjectMocks AdminUserService service;

    private final UUID userId = UUID.randomUUID();

    private User user() {
        return User.builder().id(userId).name("Ana Souza").email("ana@x.com").status("ACTIVE").build();
    }

    private Plan monthly() {
        return Plan.builder().id("premium-monthly").name("Premium Mensal")
            .price(new BigDecimal("29.90")).billingCycle("MONTHLY").build();
    }

    private Plan annual() {
        return Plan.builder().id("premium-annual").name("Premium Anual")
            .price(new BigDecimal("239.90")).billingCycle("ANNUAL").build();
    }

    // ── Listagem ─────────────────────────────────────────────────────────────

    @Test
    void listUsers_freeUserWithoutSubscription_mapsAsFreeActiveWithoutPayment() {
        when(userRepository.count()).thenReturn(1L);
        when(planRepository.findAll()).thenReturn(List.of(monthly(), annual()));
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(user())));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.empty());

        UserAdminResponse row = service.listUsers().get(0);

        assertThat(row.plan()).isEqualTo("free");
        assertThat(row.status()).isEqualTo("ACTIVE");
        assertThat(row.lastPaymentDate()).isNull();
        assertThat(row.lastPaymentValue()).isNull();
        assertThat(row.planExpiresAt()).isNull();
    }

    @Test
    void listUsers_activePremiumSubscription_mapsPlanStatusAndPayment() {
        // expiresAt no FUTURO (não expirada) — mapeia como premium vigente.
        Subscription sub = Subscription.builder()
            .user(user()).planId("premium-monthly").status("ACTIVE")
            .startedAt(Instant.parse("2026-06-02T12:00:00Z"))
            .expiresAt(Instant.parse("2099-12-31T12:00:00Z")).build();
        when(userRepository.count()).thenReturn(1L);
        when(planRepository.findAll()).thenReturn(List.of(monthly(), annual()));
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(user())));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(sub));

        UserAdminResponse row = service.listUsers().get(0);

        assertThat(row.plan()).isEqualTo("premium-monthly");
        assertThat(row.status()).isEqualTo("ACTIVE");
        assertThat(row.lastPaymentDate()).isNotNull();
        assertThat(row.lastPaymentValue()).isEqualByComparingTo("29.90");
        assertThat(row.planExpiresAt()).isEqualTo("2099-12-31");
    }

    @Test
    void listUsers_expiredPremiumSubscription_revertsToFree() {
        // Assinatura premium com validade VENCIDA → volta a free (plano/status/expiração).
        Subscription expired = Subscription.builder()
            .user(user()).planId("premium-monthly").status("ACTIVE")
            .startedAt(Instant.parse("2026-01-02T12:00:00Z"))
            .expiresAt(Instant.parse("2026-02-02T12:00:00Z")).build();
        when(userRepository.count()).thenReturn(1L);
        when(planRepository.findAll()).thenReturn(List.of(monthly(), annual()));
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(user())));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(expired));

        UserAdminResponse row = service.listUsers().get(0);

        assertThat(row.plan()).isEqualTo("free");
        assertThat(row.status()).isEqualTo("ACTIVE");       // conta ativa, só sem premium
        assertThat(row.lastPaymentValue()).isNull();
        assertThat(row.planExpiresAt()).isNull();
    }

    @Test
    void listUsers_mapsPlatformsMostRecentFirst() {
        Instant now = Instant.now();
        when(userRepository.count()).thenReturn(1L);
        when(planRepository.findAll()).thenReturn(List.of(monthly()));
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(user())));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.empty());
        when(platformAccessRepository.findByUserIdIn(List.of(userId))).thenReturn(List.of(
            UserPlatformAccess.builder().userId(userId).platform(ClientPlatform.WEB_DESKTOP)
                .lastSeenAt(now.minusSeconds(7200)).build(),
            UserPlatformAccess.builder().userId(userId).platform(ClientPlatform.APP)
                .lastSeenAt(now).build()));

        UserAdminResponse row = service.listUsers().get(0);

        assertThat(row.lastPlatform()).isEqualTo("APP");
        assertThat(row.lastPlatformAt()).isEqualTo(now);
        assertThat(row.platforms()).containsExactly("APP", "WEB_DESKTOP");
        assertThat(row.createdAt()).isNotNull();
    }

    @Test
    void listUsers_pastDueSubscription_mapsStatusPending() {
        Subscription sub = Subscription.builder()
            .user(user()).planId("premium-monthly").status("PAST_DUE").build();
        when(userRepository.count()).thenReturn(1L);
        when(planRepository.findAll()).thenReturn(List.of(monthly()));
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(user())));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(sub));

        assertThat(service.listUsers().get(0).status()).isEqualTo("PENDING");
    }

    // ── Alteração de plano ────────────────────────────────────────────────────

    @Test
    void changePlan_toPaid_createsActiveAdminSubscription() {
        Subscription manual = Subscription.builder().user(user())
            .planId("premium-annual").status("ACTIVE").provider("ADMIN").build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(user()));
        when(planRepository.findById("premium-annual")).thenReturn(Optional.of(annual()));
        when(subscriptionRepository.findByUserIdAndStatusIn(eq(userId), any())).thenReturn(List.of()); // estava free
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId))
            .thenReturn(Optional.of(manual)); // toResponse final
        when(planRepository.findAll()).thenReturn(List.of(monthly(), annual()));

        UserAdminResponse resp = service.changePlan(
            userId.toString(), new ChangePlanRequest("premium-annual", "Cortesia de suporte", null), "admin@x.com");

        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository).save(captor.capture());
        Subscription saved = captor.getValue();
        assertThat(saved.getPlanId()).isEqualTo("premium-annual");
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        assertThat(saved.getProvider()).isEqualTo("ADMIN");
        assertThat(saved.getExpiresAt()).isNull(); // sem cortesia => sem expiração
        assertThat(resp.plan()).isEqualTo("premium-annual");
    }

    @Test
    void changePlan_courtesyWithExpiry_setsSubscriptionExpiration() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user()));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(monthly()));
        when(subscriptionRepository.findByUserIdAndStatusIn(eq(userId), any())).thenReturn(List.of());
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.empty());
        when(planRepository.findAll()).thenReturn(List.of(monthly()));

        service.changePlan(userId.toString(),
            new ChangePlanRequest("premium-monthly", "Cortesia de 30 dias", LocalDate.now().plusDays(30)),
            "admin@x.com");

        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(subscriptionRepository).save(captor.capture());
        assertThat(captor.getValue().getExpiresAt()).isNotNull();
        assertThat(captor.getValue().getExpiresAt()).isAfter(Instant.now());
    }

    @Test
    void changePlan_courtesyExpiryInPast_throwsBadRequest() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user()));
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(monthly()));

        assertThatThrownBy(() -> service.changePlan(userId.toString(),
            // minusDays(2): buffer para não flakar na fronteira de data (fuso do teste vs. fuso de negócio).
            new ChangePlanRequest("premium-monthly", "Cortesia vencida", LocalDate.now().minusDays(2)), "admin@x.com"))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void changePlan_toFree_endsAllCurrentSubscriptionsWithoutMarkingCancelled() {
        Subscription active = Subscription.builder().user(user())
            .planId("premium-monthly").status("ACTIVE").createdAt(Instant.now()).build();
        Subscription olderActive = Subscription.builder().user(user())
            .planId("premium-annual").status("ACTIVE").createdAt(Instant.now().minusSeconds(3600)).build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(user()));
        when(subscriptionRepository.findByUserIdAndStatusIn(eq(userId), any()))
            .thenReturn(List.of(active, olderActive));
        // Após o downgrade, a mais recente é a encerrada pelo admin (INACTIVE).
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(active));
        when(planRepository.findAll()).thenReturn(List.of(monthly(), annual()));

        UserAdminResponse resp = service.changePlan(
            userId.toString(), new ChangePlanRequest("free", "Encerrar cortesia", null), "admin@x.com");

        // Encerra TODAS as vigentes (uma ACTIVE antiga manteria o Premium do usuário).
        assertThat(active.getStatus()).isEqualTo("INACTIVE");
        assertThat(olderActive.getStatus()).isEqualTo("INACTIVE");
        assertThat(active.getCancelledAt()).isNull(); // não é cancelamento real
        verify(subscriptionRepository).save(active);
        verify(subscriptionRepository).save(olderActive);
        verify(planRepository, never()).findById(anyString()); // free não valida no catálogo
        // Painel: plano free e conta ativa — NÃO "cancelado".
        assertThat(resp.plan()).isEqualTo("free");
        assertThat(resp.status()).isEqualTo("ACTIVE");
    }

    @Test
    void listUsers_realCancellation_showsFreePlanWithCancelledStatus() {
        Subscription cancelled = Subscription.builder()
            .user(user()).planId("premium-monthly").status("CANCELLED")
            .cancelledAt(Instant.now()).build();
        when(userRepository.count()).thenReturn(1L);
        when(planRepository.findAll()).thenReturn(List.of(monthly()));
        when(userRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(user())));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(cancelled));

        UserAdminResponse row = service.listUsers().get(0);

        assertThat(row.plan()).isEqualTo("free");
        assertThat(row.status()).isEqualTo("CANCELLED");
        assertThat(row.planExpiresAt()).isNull();
    }

    @Test
    void changePlan_unknownPlan_throwsBadRequest() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user()));
        when(planRepository.findById("inexistente")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changePlan(
            userId.toString(), new ChangePlanRequest("inexistente", "motivo qualquer", null), "admin@x.com"))
            .isInstanceOf(BusinessException.class);
    }

    @Test
    void changePlan_userNotFound_throwsNotFound() {
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changePlan(
            userId.toString(), new ChangePlanRequest("free", "motivo qualquer", null), "admin@x.com"))
            .isInstanceOf(BusinessException.class);
    }

    // ── Alteração de status da conta ──────────────────────────────────────────

    @Test
    void changeStatus_toInactive_suspendsAndRevokesTokens() {
        User u = user();
        Subscription activePremium = Subscription.builder().user(u)
            .planId("premium-monthly").status("ACTIVE").build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(u));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId))
            .thenReturn(Optional.of(activePremium));
        when(planRepository.findAll()).thenReturn(List.of(monthly()));

        UserAdminResponse resp = service.changeStatus(
            userId.toString(), new ChangeStatusRequest("INACTIVE", "Abuso"), "admin@x.com");

        assertThat(u.getStatus()).isEqualTo("INACTIVE");
        verify(userRepository).save(u);
        verify(refreshTokenService).revokeAllForUser(u);
        // Suspensão tem precedência sobre o status da assinatura ativa.
        assertThat(resp.status()).isEqualTo("INACTIVE");
    }

    @Test
    void changeStatus_toActive_reactivatesWithoutRevoking() {
        User u = User.builder().id(userId).name("Ana").email("ana@x.com").status("INACTIVE").build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(u));
        when(subscriptionRepository.findTopByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.empty());
        when(planRepository.findAll()).thenReturn(List.of(monthly()));

        UserAdminResponse resp = service.changeStatus(
            userId.toString(), new ChangeStatusRequest("ACTIVE", null), "admin@x.com");

        assertThat(u.getStatus()).isEqualTo("ACTIVE");
        verify(refreshTokenService, never()).revokeAllForUser(any());
        assertThat(resp.status()).isEqualTo("ACTIVE");
    }

    @Test
    void changeStatus_invalidValue_throwsBadRequest() {
        when(userRepository.findById(userId)).thenReturn(Optional.of(user()));

        assertThatThrownBy(() -> service.changeStatus(
            userId.toString(), new ChangeStatusRequest("CANCELLED", null), "admin@x.com"))
            .isInstanceOf(BusinessException.class);
    }
}
