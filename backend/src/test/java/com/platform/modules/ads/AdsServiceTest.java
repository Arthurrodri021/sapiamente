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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdsServiceTest {

    @Mock SettingsService settings;
    @Mock AdRewardEventRepository rewardEvents;
    @Mock UserRepository userRepository;
    @Mock UserProgressRepository progressRepository;
    @Mock CoinService coinService;
    @Mock PlanResolverService planResolver;
    @Mock HeartsService heartsService;
    @InjectMocks AdsService adsService;

    private final Map<String, String> values = new HashMap<>();
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        lenient().when(settings.getBool(anyString(), anyBoolean())).thenAnswer(inv -> {
            String v = values.get(inv.<String>getArgument(0));
            return v == null ? inv.<Boolean>getArgument(1) : Boolean.parseBoolean(v);
        });
        lenient().when(settings.getInt(anyString(), anyInt())).thenAnswer(inv -> {
            String v = values.get(inv.<String>getArgument(0));
            return v == null ? inv.<Integer>getArgument(1) : Integer.parseInt(v);
        });
        lenient().when(settings.getString(anyString(), anyString())).thenAnswer(inv -> {
            String v = values.get(inv.<String>getArgument(0));
            return v == null ? inv.<String>getArgument(1) : v;
        });
        lenient().when(settings.getZone()).thenReturn(ZoneId.of("America/Sao_Paulo"));
    }

    @Test
    void config_defaults_webOnAppOff() {
        AdsConfigResponse cfg = adsService.config();

        assertThat(cfg.enabled()).isTrue();
        assertThat(cfg.web().banner()).isTrue();
        assertThat(cfg.web().vignette()).isTrue();
        assertThat(cfg.web().trilhaVignetteEvery()).isEqualTo(5);
        assertThat(cfg.app().enabled()).isFalse();
        assertThat(cfg.app().rewarded()).isFalse();
        assertThat(cfg.app().banner()).isFalse();
    }

    @Test
    void config_masterOff_disablesEverything() {
        values.put(SettingKeys.ADS_ENABLED, "false");
        values.put(SettingKeys.ADS_APP_ENABLED, "true");

        AdsConfigResponse cfg = adsService.config();

        assertThat(cfg.web().enabled()).isFalse();
        assertThat(cfg.web().banner()).isFalse();
        assertThat(cfg.web().sidebar()).isFalse();
        assertThat(cfg.web().vignette()).isFalse();
        assertThat(cfg.app().rewarded()).isFalse();
        assertThat(cfg.app().interstitial()).isFalse();
    }

    @Test
    void config_formatToggle_onlyDisablesThatFormat() {
        values.put(SettingKeys.ADS_WEB_VIGNETTE_ENABLED, "false");

        AdsConfigResponse cfg = adsService.config();

        assertThat(cfg.web().vignette()).isFalse();
        assertThat(cfg.web().banner()).isTrue();
    }

    @Test
    void consumeSimuladoStartReward_rewardedOff_isRejected() {
        assertThatThrownBy(() -> adsService.consumeSimuladoStartReward(userId, "exam"))
            .isInstanceOf(BusinessException.class);
        verify(rewardEvents, never()).save(any());
    }

    @Test
    void consumeSimuladoStartReward_withinLimit_records() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        when(rewardEvents.countByUserIdAndRewardTypeAndCreatedAtAfter(eq(userId), eq(AdRewardEvent.TYPE_SIMULADO_START), any()))
            .thenReturn(2L);

        adsService.consumeSimuladoStartReward(userId, "exam");

        verify(rewardEvents).save(argThat(e -> e.getRewardType().equals(AdRewardEvent.TYPE_SIMULADO_START)
            && e.getReference().equals("exam") && e.getUserId().equals(userId)));
    }

    @Test
    void consumeSimuladoStartReward_dailyLimitReached_isRejected() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        when(rewardEvents.countByUserIdAndRewardTypeAndCreatedAtAfter(any(), any(), any())).thenReturn(3L);

        assertThatThrownBy(() -> adsService.consumeSimuladoStartReward(userId, "exam"))
            .isInstanceOf(BusinessException.class);
        verify(rewardEvents, never()).save(any());
    }

    @Test
    void config_exposesAdUnitsAndTrilhaReward() {
        values.put(SettingKeys.ADS_APP_UNIT_BANNER_HOME, "ca-app-pub-5142653450969334/8150048135");
        values.put(SettingKeys.ADS_APP_UNIT_TRILHA_REWARDED_INTERSTITIAL, "ca-app-pub-5142653450969334/8622400433");
        values.put(SettingKeys.ADS_REWARD_TRILHA_COINS, "7");

        AdsConfigResponse cfg = adsService.config();

        assertThat(cfg.app().units().bannerHome()).isEqualTo("ca-app-pub-5142653450969334/8150048135");
        assertThat(cfg.app().units().trilhaRewardedInterstitial()).isEqualTo("ca-app-pub-5142653450969334/8622400433");
        assertThat(cfg.app().units().powerUpRewarded()).isEmpty();
        assertThat(cfg.app().trilhaRewardCoins()).isEqualTo(7);
    }

    @Test
    void config_simuladoInterstitialsAndTrilhaTiming() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        values.put(SettingKeys.ADS_APP_SIMULADO_START_INTERSTITIAL_ENABLED, "false");
        values.put(SettingKeys.ADS_APP_TRILHA_INTERSTITIAL_MINUTES, "4");

        AdsConfigResponse.App app = adsService.config().app();

        assertThat(app.simuladoStartInterstitial()).isFalse();
        assertThat(app.simuladoEndInterstitial()).isTrue();
        assertThat(app.trilhaInterstitialMinutes()).isEqualTo(4);
        assertThat(app.trilhaInterstitialEvery()).isZero();
    }

    @Test
    void config_interstitialOff_disablesSimuladoInterstitials() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        values.put(SettingKeys.ADS_APP_INTERSTITIAL_ENABLED, "false");

        AdsConfigResponse.App app = adsService.config().app();

        assertThat(app.simuladoStartInterstitial()).isFalse();
        assertThat(app.simuladoEndInterstitial()).isFalse();
    }

    @Test
    void grantTrilhaReward_creditsCoinsAndRecords() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        User user = trilhaUser();
        UserProgress progress = UserProgress.builder().user(user).coins(10).build();
        when(progressRepository.findByUserId(user.getId())).thenReturn(Optional.of(progress));
        when(rewardEvents.save(any())).thenAnswer(inv -> {
            AdRewardEvent e = inv.getArgument(0);
            e.setId(UUID.randomUUID());
            return e;
        });
        when(coinService.credit(eq(progress), eq(5), eq(CoinService.TYPE_AD_REWARD), startsWith("ad:"))).thenReturn(15);

        TrilhaRewardResponse res = adsService.grantTrilhaReward("aluno@x.com");

        assertThat(res.coins()).isEqualTo(5);
        assertThat(res.balance()).isEqualTo(15);
        verify(rewardEvents).save(argThat(e -> e.getRewardType().equals(AdRewardEvent.TYPE_TRILHA_COINS)));
    }

    @Test
    void grantTrilhaReward_premium_isRejected() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        User user = trilhaUser();
        when(planResolver.isPremium(user.getId())).thenReturn(true);

        assertThatThrownBy(() -> adsService.grantTrilhaReward("aluno@x.com"))
            .isInstanceOf(BusinessException.class);
        verify(coinService, never()).credit(any(), anyInt(), any(), any());
    }

    @Test
    void grantTrilhaReward_interstitialOff_isRejected() {
        trilhaUser();

        assertThatThrownBy(() -> adsService.grantTrilhaReward("aluno@x.com"))
            .isInstanceOf(BusinessException.class);
        verify(coinService, never()).credit(any(), anyInt(), any(), any());
    }

    @Test
    void grantTrilhaReward_dailyLimitReached_isRejected() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        values.put(SettingKeys.ADS_REWARD_TRILHA_DAILY_LIMIT, "2");
        trilhaUser();
        when(rewardEvents.countByUserIdAndRewardTypeAndCreatedAtAfter(any(), eq(AdRewardEvent.TYPE_TRILHA_COINS), any()))
            .thenReturn(2L);

        assertThatThrownBy(() -> adsService.grantTrilhaReward("aluno@x.com"))
            .isInstanceOf(BusinessException.class);
        verify(coinService, never()).credit(any(), anyInt(), any(), any());
    }

    @Test
    void config_newPlacements_onByDefault_withUnitFallback() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        values.put(SettingKeys.ADS_APP_UNIT_POWERUP_REWARDED, "ca-app-pub-1/2");
        values.put(SettingKeys.ADS_APP_UNIT_SIMULADO_START_INTERSTITIAL, "ca-app-pub-1/3");

        AdsConfigResponse.App app = adsService.config().app();

        // V104: o anúncio do começo da Trilha saiu (o primeiro vem após X questões / Y min).
        assertThat(app.trilhaStartInterstitial()).isFalse();
        assertThat(app.simuladoPauseInterstitial()).isTrue();
        assertThat(app.powerUpUseRewarded()).isTrue();
        assertThat(app.heartsRewarded()).isTrue();
        assertThat(app.heartsRewardAmount()).isEqualTo(5);
        assertThat(app.heartsCooldownMinutes()).isEqualTo(5);
        assertThat(app.units().heartsRewarded()).isEqualTo("ca-app-pub-1/2");
        assertThat(app.units().powerUpUseRewarded()).isEqualTo("ca-app-pub-1/2");
        assertThat(app.units().trilhaStartInterstitial()).isEqualTo("ca-app-pub-1/3");
    }

    @Test
    void config_trilhaFirstAdAndReviewInterstitial_defaultsAndFallbackUnit() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        values.put(SettingKeys.ADS_APP_UNIT_TRILHA_START_INTERSTITIAL, "ca-app-pub-1/7");

        AdsConfigResponse.App app = adsService.config().app();

        assertThat(app.trilhaInterstitialMinutes()).isEqualTo(5);
        assertThat(app.trilhaFirstAdAfterQuestions()).isEqualTo(5);
        assertThat(app.trilhaFirstAdAfterMinutes()).isEqualTo(3);
        assertThat(app.reviewInterstitialEvery()).isEqualTo(5);
        assertThat(app.units().reviewInterstitial()).isEqualTo("ca-app-pub-1/7");
    }

    @Test
    void config_reviewInterstitial_offWhenInterstitialsOff() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        values.put(SettingKeys.ADS_APP_INTERSTITIAL_ENABLED, "false");
        values.put(SettingKeys.ADS_APP_REVIEW_INTERSTITIAL_EVERY, "4");

        assertThat(adsService.config().app().reviewInterstitialEvery()).isZero();
    }

    @Test
    void config_rewardedOff_disablesHeartsAndPowerUpUse() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        values.put(SettingKeys.ADS_APP_REWARDED_ENABLED, "false");

        AdsConfigResponse.App app = adsService.config().app();

        assertThat(app.heartsRewarded()).isFalse();
        assertThat(app.powerUpUseRewarded()).isFalse();
    }

    @Test
    void grantHeartsReward_firstVideo_grantsImmediately() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        User user = trilhaUser();
        UserProgress progress = heartsOut(user);
        when(rewardEvents.findFirstByUserIdAndRewardTypeOrderByCreatedAtDesc(user.getId(), AdRewardEvent.TYPE_HEARTS))
            .thenReturn(Optional.empty());
        when(rewardEvents.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(heartsService.addPurchased(user.getId(), progress, 5))
            .thenReturn(new HeartsStatus(5, 5, false, null, 0, false));

        HeartsAdRewardResponse res = adsService.grantHeartsReward("aluno@x.com");

        assertThat(res.granted()).isEqualTo(5);
        assertThat(res.lives()).isEqualTo(5);
        assertThat(res.secondsUntilNextAd()).isEqualTo(300);
        verify(rewardEvents).save(argThat(e -> e.getRewardType().equals(AdRewardEvent.TYPE_HEARTS)));
    }

    @Test
    void grantHeartsReward_secondVideoWithinCooldown_isRejected() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        User user = trilhaUser();
        heartsOut(user);
        when(rewardEvents.findFirstByUserIdAndRewardTypeOrderByCreatedAtDesc(user.getId(), AdRewardEvent.TYPE_HEARTS))
            .thenReturn(Optional.of(lastHeartsAd(user, 2)));

        assertThatThrownBy(() -> adsService.grantHeartsReward("aluno@x.com"))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("libera em");
        verify(heartsService, never()).addPurchased(any(), any(), anyInt());
    }

    @Test
    void grantHeartsReward_afterCooldown_grantsAgain() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        User user = trilhaUser();
        UserProgress progress = heartsOut(user);
        when(rewardEvents.findFirstByUserIdAndRewardTypeOrderByCreatedAtDesc(user.getId(), AdRewardEvent.TYPE_HEARTS))
            .thenReturn(Optional.of(lastHeartsAd(user, 6)));
        when(rewardEvents.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(heartsService.addPurchased(user.getId(), progress, 5))
            .thenReturn(new HeartsStatus(5, 5, false, null, 0, false));

        assertThat(adsService.grantHeartsReward("aluno@x.com").granted()).isEqualTo(5);
    }

    @Test
    void grantHeartsReward_stillHasAllHearts_isRejected() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        User user = trilhaUser();
        UserProgress progress = UserProgress.builder().user(user).lives(5).build();
        when(progressRepository.findByUserId(user.getId())).thenReturn(Optional.of(progress));
        when(heartsService.maxHearts()).thenReturn(5);
        when(heartsService.status(user.getId(), progress)).thenReturn(new HeartsStatus(5, 5, false, null, 0, false));

        assertThatThrownBy(() -> adsService.grantHeartsReward("aluno@x.com"))
            .isInstanceOf(BusinessException.class);
        verify(heartsService, never()).addPurchased(any(), any(), anyInt());
    }

    @Test
    void grantHeartsReward_premium_isRejected() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        User user = trilhaUser();
        when(planResolver.isPremium(user.getId())).thenReturn(true);

        assertThatThrownBy(() -> adsService.grantHeartsReward("aluno@x.com"))
            .isInstanceOf(BusinessException.class);
        verify(heartsService, never()).addPurchased(any(), any(), anyInt());
    }

    @Test
    void heartsAdStatus_withinCooldown_reportsWait() {
        values.put(SettingKeys.ADS_APP_ENABLED, "true");
        User user = trilhaUser();
        when(rewardEvents.findFirstByUserIdAndRewardTypeOrderByCreatedAtDesc(user.getId(), AdRewardEvent.TYPE_HEARTS))
            .thenReturn(Optional.of(lastHeartsAd(user, 1)));

        HeartsAdStatusResponse st = adsService.heartsAdStatus("aluno@x.com");

        assertThat(st.enabled()).isTrue();
        assertThat(st.available()).isFalse();
        assertThat(st.secondsUntilAvailable()).isBetween(230L, 240L);
    }

    private UserProgress heartsOut(User user) {
        UserProgress progress = UserProgress.builder().user(user).lives(0).build();
        when(progressRepository.findByUserId(user.getId())).thenReturn(Optional.of(progress));
        when(heartsService.maxHearts()).thenReturn(5);
        when(heartsService.status(user.getId(), progress)).thenReturn(new HeartsStatus(0, 5, true, null, 0, false));
        return progress;
    }

    private AdRewardEvent lastHeartsAd(User user, int minutesAgo) {
        return AdRewardEvent.builder().userId(user.getId()).rewardType(AdRewardEvent.TYPE_HEARTS)
            .createdAt(Instant.now().minus(minutesAgo, ChronoUnit.MINUTES)).build();
    }

    private User trilhaUser() {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("aluno@x.com");
        when(userRepository.findByEmail("aluno@x.com")).thenReturn(Optional.of(user));
        return user;
    }
}
