package com.platform.shared.plan;

import com.platform.shared.repository.FeatureLimitRepository;
import com.platform.shared.repository.FeatureLimitRepository.FeatureLimit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanFeatureServiceTest {

    @Mock FeatureLimitRepository featureLimitRepository;
    @InjectMocks PlanFeatureService planFeatureService;

    @Test
    void showsAds_missingConfig_defaultsToTrue() {
        when(featureLimitRepository.findByPlanIdAndFeatureKey("free", "shows_ads"))
            .thenReturn(Optional.empty());

        assertThat(planFeatureService.showsAds("free")).isTrue();
    }

    @Test
    void showsAds_premiumConfiguredFalse_isFalse() {
        when(featureLimitRepository.findByPlanIdAndFeatureKey("premium-monthly", "shows_ads"))
            .thenReturn(Optional.of(new FeatureLimit("premium-monthly", "shows_ads", null, false)));

        assertThat(planFeatureService.showsAds("premium-monthly")).isFalse();
    }

    @Test
    void nullPlanId_fallsBackToFreePlan() {
        when(featureLimitRepository.findByPlanIdAndFeatureKey("free", "unlimited_exams"))
            .thenReturn(Optional.empty());

        assertThat(planFeatureService.hasUnlimitedExams(null)).isFalse();
        verify(featureLimitRepository).findByPlanIdAndFeatureKey("free", "unlimited_exams");
    }

    @Test
    void booleanFeatures_readConfiguredValue() {
        when(featureLimitRepository.findByPlanIdAndFeatureKey("premium-monthly", "full_history"))
            .thenReturn(Optional.of(new FeatureLimit("premium-monthly", "full_history", null, true)));
        when(featureLimitRepository.findByPlanIdAndFeatureKey("premium-monthly", "advanced_dashboard"))
            .thenReturn(Optional.of(new FeatureLimit("premium-monthly", "advanced_dashboard", null, true)));

        assertThat(planFeatureService.hasFullHistory("premium-monthly")).isTrue();
        assertThat(planFeatureService.hasAdvancedDashboard("premium-monthly")).isTrue();
    }

    @Test
    void maxHistoryEntries_missingConfig_defaultsTo3() {
        when(featureLimitRepository.findByPlanIdAndFeatureKey("free", "max_history_entries"))
            .thenReturn(Optional.empty());

        assertThat(planFeatureService.maxHistoryEntries("free")).isEqualTo(3);
    }

    @Test
    void maxHistoryEntries_configured_readsIntValue() {
        when(featureLimitRepository.findByPlanIdAndFeatureKey("premium-monthly", "max_history_entries"))
            .thenReturn(Optional.of(new FeatureLimit("premium-monthly", "max_history_entries", 999, null)));

        assertThat(planFeatureService.maxHistoryEntries("premium-monthly")).isEqualTo(999);
    }

    @Test
    void nullStoredValue_fallsBackToDefault() {
        when(featureLimitRepository.findByPlanIdAndFeatureKey("free", "shows_ads"))
            .thenReturn(Optional.of(new FeatureLimit("free", "shows_ads", null, null)));

        assertThat(planFeatureService.showsAds("free")).isTrue();
    }
}
