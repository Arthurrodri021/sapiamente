package com.platform.modules.admin;

import com.platform.modules.admin.dto.ReplyContactRequest;
import com.platform.modules.contact.dto.ContactMessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Fale Conosco — moderação pelo admin (listar mensagens e responder por e-mail). */
@RestController
@RequestMapping("/api/admin/contact-messages")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Admin · Contact", description = "Mensagens de Fale Conosco (admin)")
public class AdminContactController {

    private final AdminContactService service;

    @GetMapping
    @Operation(summary = "Listar mensagens de contato (filtro opcional por status)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<List<ContactMessageResponse>> list(@RequestParam(required = false) String status) {
        return ResponseEntity.ok(service.list(status));
    }

    @GetMapping("/count")
    @Operation(summary = "Contagem de mensagens pendentes (badge)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Map<String, Long>> countPending() {
        return ResponseEntity.ok(Map.of("pending", service.countPending()));
    }

    @PostMapping("/{id}/reply")
    @Operation(summary = "Responder uma mensagem (envia e-mail ao remetente)",
        security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<ContactMessageResponse> reply(
        @PathVariable UUID id,
        @Valid @RequestBody ReplyContactRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        return ResponseEntity.ok(service.reply(id, request.reply(), userDetails.getUsername()));
    }
}
