package com.platform.modules.billing;

import com.platform.modules.billing.entity.CoinPackage;
import com.platform.shared.coins.CoinService;
import com.platform.shared.email.EmailProvider;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.payment.PaymentProvider;
import com.platform.shared.payment.dto.CheckoutResponse;
import com.platform.shared.payment.dto.CoinCheckoutResponse;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.env.MockEnvironment;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CoinStoreServiceTest {

    @Mock CoinPackageRepository packageRepository;
    @Mock UserRepository userRepository;
    @Mock UserProgressRepository userProgressRepository;
    @Mock CoinService coinService;
    @Mock SettingsService settingsService;
    @Mock EmailProvider emailProvider;
    @Mock PaymentProvider paymentProvider;

    private CoinStoreService service;

    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        // Ambiente não-prod (perfil test) → crédito local imediato; loja habilitada.
        service = new CoinStoreService(packageRepository, userRepository, userProgressRepository,
            coinService, settingsService, new MockEnvironment(), emailProvider, paymentProvider);
        user = User.builder().id(userId).name("Ana").email("ana@x.com").passwordHash("h").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        lenient().when(settingsService.getBool(anyString(), anyBoolean())).thenReturn(true);
    }

    private CoinPackage pkg(String code, int coins, int bonus) {
        return CoinPackage.builder()
            .packageId(UUID.randomUUID()).code(code).name("Pacote")
            .coins(coins).bonus(bonus).price(new BigDecimal("19.90")).active(true).position(0)
            .build();
    }

    @Test
    void checkout_local_creditsPackageTotalImmediately() {
        when(packageRepository.findByCodeAndActiveTrue("pack-m")).thenReturn(Optional.of(pkg("pack-m", 500, 50)));
        UserProgress progress = UserProgress.builder().user(user).coins(50).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(coinService.credit(any(), eq(550), eq(CoinService.TYPE_PURCHASE), anyString())).thenReturn(600);

        CoinCheckoutResponse res = service.checkout("ana@x.com", "pack-m");

        assertThat(res.status()).isEqualTo("CREDITED");
        assertThat(res.coinsCredited()).isEqualTo(550);
        assertThat(res.newBalance()).isEqualTo(600);
        verify(coinService).credit(progress, 550, CoinService.TYPE_PURCHASE, "pkg:pack-m");
        verify(emailProvider).sendCoinsPurchased("ana@x.com", 550, 600);
    }

    @Test
    void checkout_unknownPackage_isNotFound() {
        when(packageRepository.findByCodeAndActiveTrue("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.checkout("ana@x.com", "nope"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void checkout_prod_delegatesToGatewayReturningPending() {
        // Perfil prod → sem crédito local: cria o checkout no gateway e devolve PENDING.
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        CoinStoreService prodService = new CoinStoreService(packageRepository, userRepository,
            userProgressRepository, coinService, settingsService, prodEnv, emailProvider, paymentProvider);

        when(packageRepository.findByCodeAndActiveTrue("pack-m")).thenReturn(Optional.of(pkg("pack-m", 500, 50)));
        when(paymentProvider.createCoinCheckout(eq("ana@x.com"), eq("pack-m"), anyString(), any()))
            .thenReturn(new CheckoutResponse("https://asaas.example/link/abc", "ASAAS"));

        CoinCheckoutResponse res = prodService.checkout("ana@x.com", "pack-m");

        assertThat(res.status()).isEqualTo("PENDING");
        assertThat(res.checkoutUrl()).isEqualTo("https://asaas.example/link/abc");
        assertThat(res.provider()).isEqualTo("ASAAS");
        assertThat(res.coinsCredited()).isEqualTo(550);
        verify(coinService, never()).credit(any(), anyInt(), anyString(), anyString());
    }

    @Test
    void creditFromWebhook_creditsPackageTotalOnce() {
        when(coinService.alreadyProcessed(userId, "asaas:pay-1")).thenReturn(false);
        when(packageRepository.findByCode("pack-m")).thenReturn(Optional.of(pkg("pack-m", 500, 50)));
        UserProgress progress = UserProgress.builder().user(user).coins(0).build();
        when(userProgressRepository.findByUserId(userId)).thenReturn(Optional.of(progress));
        when(coinService.credit(any(), eq(550), eq(CoinService.TYPE_PURCHASE), eq("asaas:pay-1"))).thenReturn(550);

        service.creditFromWebhook(user, "pack-m", "pay-1");

        verify(coinService).credit(progress, 550, CoinService.TYPE_PURCHASE, "asaas:pay-1");
        verify(emailProvider).sendCoinsPurchased("ana@x.com", 550, 550);
    }

    @Test
    void creditFromWebhook_duplicatePayment_doesNotCreditAgain() {
        when(coinService.alreadyProcessed(userId, "asaas:pay-1")).thenReturn(true);

        service.creditFromWebhook(user, "pack-m", "pay-1");

        verify(coinService, never()).credit(any(), anyInt(), anyString(), anyString());
        verify(emailProvider, never()).sendCoinsPurchased(anyString(), anyInt(), anyInt());
    }
}
