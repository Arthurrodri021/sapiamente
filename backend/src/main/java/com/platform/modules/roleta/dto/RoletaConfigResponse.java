package com.platform.modules.roleta.dto;

public record RoletaConfigResponse(
    boolean livesGate,
    int maxLives,
    int adFreq,
    int adaptTrigger,
    int regenSec,
    boolean filtersPremiumOnly,  // filtros Prova/Dificuldade exclusivos do Premium
    int heartSingleCost,         // moedas por 1 coração avulso
    int heartPackCost,           // moedas pelo pacote de corações
    int heartPackSize            // corações no pacote
) {}
