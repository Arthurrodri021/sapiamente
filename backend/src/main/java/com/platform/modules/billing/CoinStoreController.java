package com.platform.modules.billing;

import com.platform.shared.payment.dto.CoinCheckoutRequest;
import com.platform.shared.payment.dto.CoinCheckoutResponse;
import com.platform.shared.payment.dto.CoinPackageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Loja de moedas: listagem de pacotes e compra. */
@RestController
@RequiredArgsConstructor
@Tag(name = "Loja de Moedas", description = "Pacotes de moedas e compra")
public class CoinStoreController {

    private final CoinStoreService coinStoreService;

    @GetMapping("/api/coin-packages")
    @Operation(summary = "Listar pacotes de moedas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<CoinPackageResponse>> listPackages() {
        return ResponseEntity.ok(coinStoreService.listPackages());
    }

    @PostMapping("/api/billing/coins/checkout")
    @Operation(summary = "Comprar um pacote de moedas", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<CoinCheckoutResponse> checkout(
        @AuthenticationPrincipal UserDetails user,
        @Valid @RequestBody CoinCheckoutRequest request
    ) {
        return ResponseEntity.ok(coinStoreService.checkout(user.getUsername(), request.packageCode()));
    }
}
