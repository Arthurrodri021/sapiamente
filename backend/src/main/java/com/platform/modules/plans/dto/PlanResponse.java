package com.platform.modules.plans.dto;

import java.util.List;

public record PlanResponse(
    String id,
    String name,
    double price,
    String billingCycle,
    List<String> features,
    /** Produto de assinatura no Google Play (o app compra por ele); nulo = só na web. */
    String googleProductId
) {}
