package com.platform.shared.payment.dto;

/**
 * Resultado do checkout de moedas.
 * - status CREDITED: moedas já creditadas (fluxo local/Mock) — newBalance preenchido.
 * - status PENDING:  redirecionar para checkoutUrl; crédito ocorre no webhook do gateway.
 */
public record CoinCheckoutResponse(
    String status,        // CREDITED | PENDING
    String checkoutUrl,   // null quando CREDITED
    String provider,      // MOCK | ASAAS
    int coinsCredited,    // total creditado quando CREDITED
    Integer newBalance    // saldo após crédito quando CREDITED
) {}
