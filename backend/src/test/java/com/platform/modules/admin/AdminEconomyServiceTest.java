package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminEconomyDtos.*;
import com.platform.modules.billing.CoinPackageRepository;
import com.platform.modules.billing.entity.CoinPackage;
import com.platform.modules.plans.PlanRepository;
import com.platform.modules.plans.entity.Plan;
import com.platform.shared.coins.CoinService;
import com.platform.shared.coins.CoinTransactionRepository;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminEconomyServiceTest {

    @Mock PlanRepository planRepository;
    @Mock CoinPackageRepository coinPackageRepository;
    @Mock UserRepository userRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock CoinTransactionRepository coinTransactionRepository;
    @Mock SettingsService settingsService;

    private AdminEconomyService service;
    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        CoinService coinService = new CoinService(coinTransactionRepository);
        service = new AdminEconomyService(planRepository, coinPackageRepository,
            userRepository, userProgressRepository, coinService, settingsService);
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        when(settingsService.getInt(anyString(), anyInt())).thenAnswer(inv -> inv.getArgument(1));
    }

    @Test
    void updatePlan_changesPriceAndActive() {
        Plan plan = Plan.builder().id("premium-monthly").name("Premium")
            .price(new BigDecimal("29.90")).billingCycle("MONTHLY").active(true).build();
        when(planRepository.findById("premium-monthly")).thenReturn(Optional.of(plan));

        PlanAdminResponse res = service.updatePlan("premium-monthly",
            new UpdatePlanRequest(null, new BigDecimal("39.90"), false));

        assertThat(plan.getPrice()).isEqualByComparingTo("39.90");
        assertThat(plan.isActive()).isFalse();
        assertThat(res.price()).isEqualByComparingTo("39.90");
    }

    @Test
    void updateCoinPackage_changesCoinsAndPrice() {
        UUID id = UUID.randomUUID();
        CoinPackage pkg = CoinPackage.builder().packageId(id).code("pack-m").name("Pacote")
            .coins(500).bonus(50).price(new BigDecimal("19.90")).active(true).position(1).build();
        when(coinPackageRepository.findById(id)).thenReturn(Optional.of(pkg));

        CoinPackageAdminResponse res = service.updateCoinPackage(id,
            new UpdateCoinPackageRequest(null, 600, null, new BigDecimal("24.90"), null, null));

        assertThat(pkg.getCoins()).isEqualTo(600);
        assertThat(pkg.getPrice()).isEqualByComparingTo("24.90");
        assertThat(res.coins()).isEqualTo(600);
    }

    @Test
    void grant_addsCoinsAndSetsLives() {
        UserProgress progress = UserProgress.builder().user(user).coins(10).lives(2).build();
        when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));

        GrantResponse res = service.grant(new GrantRequest("ana@x.com", 50, 5), "admin@x.com");

        assertThat(progress.getCoins()).isEqualTo(60); // 10 + 50
        assertThat(progress.getLives()).isEqualTo(5);
        assertThat(progress.getHeartsResetAt()).isNull();
        assertThat(res.coins()).isEqualTo(60);
        assertThat(res.lives()).isEqualTo(5);
    }
}
