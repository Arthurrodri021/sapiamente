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
import com.platform.shared.payment.dto.CoinPackageResponse;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

/**
 * Loja de moedas. Lista pacotes e processa a compra.
 *
 * Sem gateway real (Mock/dev), a compra credita as moedas imediatamente. Com gateway
 * real (Asaas), a compra deve criar uma cobrança avulsa e o crédito acontece no webhook
 * (externalReference marcado como COINS) — wiring de produção pendente, consistente com
 * o estado "Asaas sandbox/prod pendente" das assinaturas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CoinStoreService {

    private final CoinPackageRepository packageRepository;
    private final UserRepository userRepository;
    private final UserProgressRepository userProgressRepository;
    private final CoinService coinService;
    private final SettingsService settingsService;
    private final Environment environment;
    private final EmailProvider emailProvider;
    private final PaymentProvider paymentProvider;

    private boolean coinStoreEnabled() {
        return settingsService.getBool(SettingKeys.FEATURE_COIN_STORE_ENABLED, true);
    }

    /** Fora de produção a compra credita na hora (sem cobrança real); em prod, exige gateway. */
    private boolean isLocalCredit() {
        return !Arrays.asList(environment.getActiveProfiles()).contains("prod");
    }

    @Transactional(readOnly = true)
    public List<CoinPackageResponse> listPackages() {
        if (!coinStoreEnabled()) return List.of();   // Loja desligada no painel admin
        return packageRepository.findByActiveTrueOrderByPositionAsc().stream()
            .map(p -> new CoinPackageResponse(
                p.getCode(), p.getName(), p.getCoins(), p.getBonus(), p.total(), p.getPrice()))
            .toList();
    }

    @Transactional
    public CoinCheckoutResponse checkout(String userEmail, String packageCode) {
        if (!coinStoreEnabled()) {
            throw BusinessException.badRequest("A Loja de moedas está desabilitada no momento.");
        }
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));
        CoinPackage pkg = packageRepository.findByCodeAndActiveTrue(packageCode)
            .orElseThrow(() -> BusinessException.notFound("Pacote de moedas"));

        if (isLocalCredit()) {
            UserProgress progress = userProgressRepository.findByUserId(user.getId())
                .orElseGet(() -> UserProgress.builder().user(user).build());
            int balance = coinService.credit(progress, pkg.total(), CoinService.TYPE_PURCHASE, "pkg:" + pkg.getCode());
            userProgressRepository.save(progress);
            log.info("event=coins_purchase_local userId={} pkg={} coins={}", user.getId(), pkg.getCode(), pkg.total());
            emailProvider.sendCoinsPurchased(user.getEmail(), pkg.total(), balance);
            return new CoinCheckoutResponse("CREDITED", null, "LOCAL", pkg.total(), balance);
        }

        // Produção: cria a cobrança avulsa no gateway (payment link DETACHED, externalReference
        // = userId|packageCode|COINS). O crédito ocorre no webhook (creditFromWebhook, idempotente).
        CheckoutResponse checkout = paymentProvider.createCoinCheckout(
            user.getEmail(), pkg.getCode(), pkg.getName(), pkg.getPrice());
        log.info("event=coins_purchase_checkout_created userId={} pkg={} provider={}",
            user.getId(), pkg.getCode(), checkout.provider());
        return new CoinCheckoutResponse("PENDING", checkout.checkoutUrl(), checkout.provider(), pkg.total(), null);
    }

    /**
     * Crédito das moedas após confirmação de pagamento no gateway (chamado pelo webhook via BillingService).
     * Idempotente: dedup pela referência "asaas:&lt;paymentId&gt;" no ledger — reentrega do webhook não duplica.
     * Não depende da flag da Loja nem de o pacote ainda estar ativo: honra uma compra já paga.
     */
    @Transactional
    public void creditFromWebhook(User user, String packageCode, String providerPaymentId) {
        String reference = "asaas:" + providerPaymentId;
        if (coinService.alreadyProcessed(user.getId(), reference)) {
            log.info("event=coins_purchase_gateway_duplicate userId={} ref={}", user.getId(), reference);
            return;
        }
        CoinPackage pkg = packageRepository.findByCode(packageCode).orElse(null);
        if (pkg == null) {
            log.warn("event=coins_purchase_gateway_package_not_found userId={} pkg={}", user.getId(), packageCode);
            return;
        }
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
        int balance = coinService.credit(progress, pkg.total(), CoinService.TYPE_PURCHASE, reference);
        userProgressRepository.save(progress);
        log.info("event=coins_purchase_gateway_credited userId={} pkg={} coins={} ref={}",
            user.getId(), pkg.getCode(), pkg.total(), reference);
        emailProvider.sendCoinsPurchased(user.getEmail(), pkg.total(), balance);
    }
}
