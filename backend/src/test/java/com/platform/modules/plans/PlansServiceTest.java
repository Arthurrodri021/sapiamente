package com.platform.modules.plans;

import com.platform.modules.plans.dto.PlanResponse;
import com.platform.modules.plans.entity.Plan;
import com.platform.modules.plans.entity.PlanFeature;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlansServiceTest {

    @Mock PlanRepository planRepository;
    @InjectMocks PlansService plansService;

    private Plan plan(String id, String name, String price, String cycle, String... features) {
        Plan p = Plan.builder()
            .id(id).name(name).price(new BigDecimal(price)).billingCycle(cycle)
            .build();
        for (String f : features) {
            p.getFeatures().add(new PlanFeature(null, p, f));
        }
        return p;
    }

    @Test
    void listPlans_mapsActivePlansWithFeatures() {
        when(planRepository.findAllByActiveTrueOrderByPriceAsc()).thenReturn(List.of(
            plan("free", "Gratuito", "0.00", "NONE", "Simulados básicos", "Anúncios"),
            plan("premium-monthly", "Premium Mensal", "29.90", "MONTHLY", "Sem anúncios")
        ));

        List<PlanResponse> plans = plansService.listPlans();

        assertThat(plans).hasSize(2);
        assertThat(plans.get(0).id()).isEqualTo("free");
        assertThat(plans.get(0).price()).isZero();
        assertThat(plans.get(0).features()).containsExactly("Simulados básicos", "Anúncios");
        assertThat(plans.get(1).id()).isEqualTo("premium-monthly");
        assertThat(plans.get(1).price()).isEqualTo(29.90);
        assertThat(plans.get(1).billingCycle()).isEqualTo("MONTHLY");
    }

    @Test
    void listPlans_noActivePlans_returnsEmptyList() {
        when(planRepository.findAllByActiveTrueOrderByPriceAsc()).thenReturn(List.of());

        assertThat(plansService.listPlans()).isEmpty();
    }
}
