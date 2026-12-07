package com.platform.modules.plans;

import com.platform.modules.plans.dto.PlanResponse;
import com.platform.modules.plans.entity.Plan;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PlansService {

    private final PlanRepository planRepository;

    @Transactional(readOnly = true)
    public List<PlanResponse> listPlans() {
        return planRepository.findAllByActiveTrueOrderByPriceAsc()
            .stream()
            .map(this::toResponse)
            .toList();
    }

    private PlanResponse toResponse(Plan plan) {
        List<String> features = plan.getFeatures().stream()
            .map(f -> f.getFeature())
            .toList();
        return new PlanResponse(
            plan.getId(),
            plan.getName(),
            plan.getPrice().doubleValue(),
            plan.getBillingCycle(),
            features,
            plan.getGoogleProductId()
        );
    }
}
