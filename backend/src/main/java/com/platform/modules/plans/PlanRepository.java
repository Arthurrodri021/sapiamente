package com.platform.modules.plans;

import com.platform.modules.plans.entity.Plan;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PlanRepository extends JpaRepository<Plan, String> {
    List<Plan> findAllByActiveTrueOrderByPriceAsc();

    /** Plano vendido no app pelo produto de assinatura do Google Play. */
    Optional<Plan> findByGoogleProductId(String googleProductId);
}
