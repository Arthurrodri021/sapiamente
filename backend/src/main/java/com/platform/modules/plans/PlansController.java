package com.platform.modules.plans;

import com.platform.modules.plans.dto.PlanResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
@Tag(name = "Plans", description = "Planos disponíveis")
public class PlansController {

    private final PlansService plansService;

    @GetMapping
    @Operation(summary = "Listar todos os planos disponíveis")
    public ResponseEntity<List<PlanResponse>> listPlans() {
        return ResponseEntity.ok(plansService.listPlans());
    }
}
