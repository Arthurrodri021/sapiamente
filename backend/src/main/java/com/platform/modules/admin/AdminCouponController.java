package com.platform.modules.admin;

import com.platform.modules.admin.dto.AdminCouponDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Administração de cupons de desconto (somente ADMIN). */
@RestController
@RequestMapping("/api/admin/coupons")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Admin · Cupons", description = "Cupons de desconto: listar, criar e remover (somente ADMIN)")
public class AdminCouponController {

    private final AdminCouponService couponService;

    @GetMapping
    @Operation(summary = "Listar cupons", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<CouponResponse>> list() {
        return ResponseEntity.ok(couponService.list());
    }

    @PostMapping
    @Operation(summary = "Criar cupom", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<CouponResponse> create(@Valid @RequestBody CreateCouponRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(couponService.create(req));
    }

    @DeleteMapping("/{code}")
    @Operation(summary = "Remover cupom", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> delete(@PathVariable String code) {
        couponService.delete(code);
        return ResponseEntity.noContent().build();
    }
}
