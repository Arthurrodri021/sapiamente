package com.platform.shared.plan;

import com.platform.shared.repository.FeatureLimitRepository;
import com.platform.shared.repository.FeatureLimitRepository.FeatureLimit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PlanFeatureService {

    private final FeatureLimitRepository featureLimitRepository;

    public boolean hasUnlimitedExams(String planId) {
        return getBool(planId, "unlimited_exams", false);
    }

    public boolean hasFullHistory(String planId) {
        return getBool(planId, "full_history", false);
    }

    public boolean hasAdvancedDashboard(String planId) {
        return getBool(planId, "advanced_dashboard", false);
    }

    public boolean hasSubjectAnalysis(String planId) {
        return getBool(planId, "subject_analysis", false);
    }

    public boolean hasFullRanking(String planId) {
        return getBool(planId, "full_ranking", false);
    }

    public boolean showsAds(String planId) {
        return getBool(planId, "shows_ads", true);
    }

    public int maxHistoryEntries(String planId) {
        return getInt(planId, "max_history_entries", 3);
    }

    private boolean getBool(String planId, String key, boolean defaultValue) {
        return find(planId, key)
            .map(FeatureLimit::getBoolValue)
            .map(v -> v != null ? v : defaultValue)
            .orElse(defaultValue);
    }

    private int getInt(String planId, String key, int defaultValue) {
        return find(planId, key)
            .map(FeatureLimit::getIntValue)
            .map(v -> v != null ? v : defaultValue)
            .orElse(defaultValue);
    }

    private Optional<FeatureLimit> find(String planId, String key) {
        String safePlanId = (planId == null) ? "free" : planId;
        return featureLimitRepository.findByPlanIdAndFeatureKey(safePlanId, key);
    }
}
