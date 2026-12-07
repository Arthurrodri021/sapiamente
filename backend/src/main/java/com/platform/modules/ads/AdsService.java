package com.platform.modules.ads;

import com.platform.modules.ads.dto.AdsConfigResponse;
import com.platform.modules.ads.dto.HeartsAdRewardResponse;
import com.platform.modules.ads.dto.HeartsAdStatusResponse;
import com.platform.modules.ads.dto.TrilhaRewardResponse;
import com.platform.shared.coins.CoinService;
import com.platform.shared.hearts.HeartsService;
import com.platform.shared.hearts.HeartsStatus;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/**
 * Anúncios: monta a configuração pública a partir de {@code app_settings} (editável no admin) e
 * concede as recompensas do anúncio Premiado (rewarded) do app.
 *
 * <p>Confiança: hoje o servidor acredita no cliente de que o anúncio foi assistido. Para limitar
 * abuso, as recompensas só valem com o Premiado ligado e o início grátis de simulado tem limite
 * diário. Endurecer com a verificação server-side do AdMob (SSV) quando o SDK real entrar.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdsService {

    private final SettingsService settings;
    private final AdRewardEventRepository rewardEvents;
    private final UserRepository userRepository;
    private final UserProgressRepository progressRepository;
    private final CoinService coinService;
    private final PlanResolverService planResolver;
    private final HeartsService heartsService;

    public AdsConfigResponse config() {
        boolean master = settings.getBool(SettingKeys.ADS_ENABLED, true);

        boolean web = master && settings.getBool(SettingKeys.ADS_WEB_ENABLED, true);
        AdsConfigResponse.Web webCfg = new AdsConfigResponse.Web(
            web,
            web && settings.getBool(SettingKeys.ADS_WEB_BANNER_ENABLED, true),
            web && settings.getBool(SettingKeys.ADS_WEB_SIDEBAR_ENABLED, true),
            web && settings.getBool(SettingKeys.ADS_WEB_VIGNETTE_ENABLED, true),
            Math.max(1, settings.getInt(SettingKeys.ADS_WEB_TRILHA_VIGNETTE_EVERY, 5)),
            Math.max(0, settings.getInt(SettingKeys.ADS_WEB_VIGNETTE_SKIP_SECONDS, 5))
        );

        boolean app = master && settings.getBool(SettingKeys.ADS_APP_ENABLED, false);
        boolean interstitial = app && settings.getBool(SettingKeys.ADS_APP_INTERSTITIAL_ENABLED, true);
        boolean rewarded = app && settings.getBool(SettingKeys.ADS_APP_REWARDED_ENABLED, true);
        String powerUpUnit = unit(SettingKeys.ADS_APP_UNIT_POWERUP_REWARDED);
        // Blocos novos (V87): se ficarem vazios, reaproveitam um bloco do mesmo formato.
        String trilhaStartUnit = unitOr(SettingKeys.ADS_APP_UNIT_TRILHA_START_INTERSTITIAL,
            unit(SettingKeys.ADS_APP_UNIT_SIMULADO_START_INTERSTITIAL));
        AdsConfigResponse.App appCfg = new AdsConfigResponse.App(
            app,
            app && settings.getBool(SettingKeys.ADS_APP_BANNER_ENABLED, true),
            rewarded,
            interstitial,
            interstitial && settings.getBool(SettingKeys.ADS_APP_SIMULADO_START_INTERSTITIAL_ENABLED, true),
            interstitial && settings.getBool(SettingKeys.ADS_APP_SIMULADO_END_INTERSTITIAL_ENABLED, true),
            Math.max(0, settings.getInt(SettingKeys.ADS_APP_TRILHA_INTERSTITIAL_EVERY, 0)),
            Math.max(0, settings.getInt(SettingKeys.ADS_APP_TRILHA_INTERSTITIAL_MINUTES, 5)),
            simuladoStartDailyLimit(),
            trilhaRewardCoins(),
            interstitial && settings.getBool(SettingKeys.ADS_APP_TRILHA_START_INTERSTITIAL_ENABLED, false),
            interstitial && settings.getBool(SettingKeys.ADS_APP_SIMULADO_PAUSE_INTERSTITIAL_ENABLED, true),
            rewarded && settings.getBool(SettingKeys.ADS_APP_POWERUP_USE_REWARDED_ENABLED, true),
            heartsRewardedEnabled(rewarded),
            heartsAmount(),
            heartsCooldownMinutes(),
            new AdsConfigResponse.Units(
                unit(SettingKeys.ADS_APP_UNIT_BANNER_HOME),
                unit(SettingKeys.ADS_APP_UNIT_SIMULADO_START_INTERSTITIAL),
                unit(SettingKeys.ADS_APP_UNIT_SIMULADO_RESULT_INTERSTITIAL),
                unit(SettingKeys.ADS_APP_UNIT_CHALLENGE_INTERSTITIAL),
                unit(SettingKeys.ADS_APP_UNIT_SIMULADO_REWARDED),
                unit(SettingKeys.ADS_APP_UNIT_TRILHA_REWARDED_INTERSTITIAL),
                powerUpUnit,
                trilhaStartUnit,
                unitOr(SettingKeys.ADS_APP_UNIT_POWERUP_USE_REWARDED, powerUpUnit),
                unitOr(SettingKeys.ADS_APP_UNIT_HEARTS_REWARDED, powerUpUnit),
                // V104: sem bloco próprio, a Revisão usa o intersticial da Trilha.
                unitOr(SettingKeys.ADS_APP_UNIT_REVIEW_INTERSTITIAL, trilhaStartUnit)
            ),
            Math.max(0, settings.getInt(SettingKeys.ADS_APP_TRILHA_FIRST_AD_AFTER_QUESTIONS, 5)),
            Math.max(0, settings.getInt(SettingKeys.ADS_APP_TRILHA_FIRST_AD_AFTER_MINUTES, 3)),
            interstitial ? Math.max(0, settings.getInt(SettingKeys.ADS_APP_REVIEW_INTERSTITIAL_EVERY, 5)) : 0
        );

        return new AdsConfigResponse(master, webCfg, appCfg);
    }

    /** O Premiado do app está ligado (chave geral && app && rewarded). */
    public boolean rewardedEnabled() {
        return config().app().rewarded();
    }

    /**
     * Registra o início grátis de um simulado via Premiado (roda na transação do início).
     * 400 se o Premiado estiver desligado ou se o limite diário já foi atingido.
     */
    public void consumeSimuladoStartReward(UUID userId, String examId) {
        requireRewarded();
        int limit = simuladoStartDailyLimit();
        ZoneId zone = settings.getZone();
        long usedToday = rewardEvents.countByUserIdAndRewardTypeAndCreatedAtAfter(
            userId, AdRewardEvent.TYPE_SIMULADO_START, LocalDate.now(zone).atStartOfDay(zone).toInstant());
        if (usedToday >= limit) {
            throw BusinessException.badRequest(
                "Você já usou os simulados grátis por anúncio de hoje. Volte amanhã!");
        }
        record(userId, AdRewardEvent.TYPE_SIMULADO_START, examId);
    }

    /**
     * Recompensa do intersticial premiado da Trilha: credita {@code ads.reward.trilha_coins} moedas.
     * 400 se o intersticial estiver desligado, se o usuário for Premium (não vê anúncio) ou se o
     * limite diário já foi atingido. Retorna o novo saldo.
     */
    @Transactional
    public TrilhaRewardResponse grantTrilhaReward(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));
        if (!config().app().interstitial()) {
            throw BusinessException.badRequest("Anúncio premiado indisponível no momento.");
        }
        if (planResolver.isPremium(user.getId())) {
            throw BusinessException.badRequest("Assinantes Premium não veem anúncios.");
        }
        int limit = Math.max(0, settings.getInt(SettingKeys.ADS_REWARD_TRILHA_DAILY_LIMIT, 20));
        ZoneId zone = settings.getZone();
        long usedToday = rewardEvents.countByUserIdAndRewardTypeAndCreatedAtAfter(
            user.getId(), AdRewardEvent.TYPE_TRILHA_COINS, LocalDate.now(zone).atStartOfDay(zone).toInstant());
        if (usedToday >= limit) {
            throw BusinessException.badRequest("Você já ganhou todas as recompensas por anúncio de hoje. Volte amanhã!");
        }
        UserProgress progress = progressRepository.findByUserId(user.getId())
            .orElseThrow(() -> BusinessException.notFound("Progresso"));
        int coins = trilhaRewardCoins();
        AdRewardEvent event = record(user.getId(), AdRewardEvent.TYPE_TRILHA_COINS, null);
        int balance = coinService.credit(progress, coins, CoinService.TYPE_AD_REWARD, "ad:" + event.getId());
        progressRepository.save(progress);
        return new TrilhaRewardResponse(coins, balance);
    }

    /** Situação do vídeo de corações: liberado agora ou quantos segundos faltam. */
    public HeartsAdStatusResponse heartsAdStatus(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));
        boolean enabled = heartsRewardedEnabled(config().app().rewarded()) && !planResolver.isPremium(user.getId());
        long wait = enabled ? secondsUntilNextHeartsAd(user.getId()) : 0;
        return new HeartsAdStatusResponse(enabled, enabled && wait == 0, wait, heartsAmount(), heartsCooldownMinutes());
    }

    /**
     * Recompensa do vídeo de corações (corações acabaram): credita {@code ads.reward.hearts_amount}
     * corações. O primeiro vídeo é liberado na hora; depois, só após
     * {@code ads.reward.hearts_cooldown_minutes} desde o último. Usa a mesma concessão da compra
     * de corações — a recarga por tempo segue as regras de sempre.
     * 400 se desligado, se Premium, se ainda tem todos os corações ou se o intervalo não passou.
     */
    @Transactional
    public HeartsAdRewardResponse grantHeartsReward(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));
        if (!heartsRewardedEnabled(config().app().rewarded())) {
            throw BusinessException.badRequest("Vídeo de corações indisponível no momento.");
        }
        if (planResolver.isPremium(user.getId())) {
            throw BusinessException.badRequest("Seu plano já tem corações ilimitados.");
        }
        UserProgress progress = progressRepository.findByUserId(user.getId())
            .orElseThrow(() -> BusinessException.notFound("Progresso"));
        if (heartsService.status(user.getId(), progress).lives() >= heartsService.maxHearts()) {
            throw BusinessException.badRequest("Você ainda tem todos os seus corações.");
        }
        long wait = secondsUntilNextHeartsAd(user.getId());
        if (wait > 0) {
            throw BusinessException.badRequest(
                "O próximo vídeo de corações libera em " + formatWait(wait) + ".");
        }
        int amount = heartsAmount();
        record(user.getId(), AdRewardEvent.TYPE_HEARTS, null);
        HeartsStatus hs = heartsService.addPurchased(user.getId(), progress, amount);
        return new HeartsAdRewardResponse(
            amount, hs.lives(), hs.max(), hs.blocked(),
            hs.resetAt() != null ? hs.resetAt().toString() : null,
            hs.secondsToReset(), hs.premium(),
            heartsCooldownMinutes() * 60L);
    }

    private long secondsUntilNextHeartsAd(UUID userId) {
        return rewardEvents.findFirstByUserIdAndRewardTypeOrderByCreatedAtDesc(userId, AdRewardEvent.TYPE_HEARTS)
            .map(last -> {
                Instant next = last.getCreatedAt().plus(Duration.ofMinutes(heartsCooldownMinutes()));
                return Math.max(0, Duration.between(Instant.now(), next).toSeconds());
            })
            .orElse(0L);
    }

    private static String formatWait(long seconds) {
        long m = seconds / 60;
        long sec = seconds % 60;
        return m > 0 ? String.format("%d min %02d s", m, sec) : sec + " s";
    }

    private boolean heartsRewardedEnabled(boolean rewarded) {
        return rewarded && settings.getBool(SettingKeys.ADS_APP_HEARTS_REWARDED_ENABLED, true);
    }

    private int heartsAmount() {
        return Math.max(1, settings.getInt(SettingKeys.ADS_REWARD_HEARTS_AMOUNT, 5));
    }

    private int heartsCooldownMinutes() {
        return Math.max(0, settings.getInt(SettingKeys.ADS_REWARD_HEARTS_COOLDOWN_MINUTES, 5));
    }

    /** Registra a liberação da nota de uma tentativa via Premiado. 400 se o Premiado estiver desligado. */
    public void consumeScoreUnlockReward(UUID userId, String attemptId) {
        requireRewarded();
        record(userId, AdRewardEvent.TYPE_SCORE_UNLOCK, attemptId);
    }

    private void requireRewarded() {
        if (!rewardedEnabled()) {
            throw BusinessException.badRequest("Anúncio premiado indisponível no momento.");
        }
    }

    private AdRewardEvent record(UUID userId, String type, String reference) {
        AdRewardEvent event = rewardEvents.save(AdRewardEvent.builder()
            .userId(userId)
            .rewardType(type)
            .reference(reference)
            .build());
        log.info("event=ad_reward_granted type={} userId={} ref={}", type, userId, reference);
        return event;
    }

    private int trilhaRewardCoins() {
        return Math.max(0, settings.getInt(SettingKeys.ADS_REWARD_TRILHA_COINS, 5));
    }

    private String unit(String key) {
        return settings.getString(key, "");
    }

    private String unitOr(String key, String fallback) {
        String v = unit(key);
        return v == null || v.isBlank() ? fallback : v;
    }

    private int simuladoStartDailyLimit() {
        return Math.max(0, settings.getInt(SettingKeys.ADS_REWARD_SIMULADO_START_DAILY_LIMIT, 3));
    }
}
