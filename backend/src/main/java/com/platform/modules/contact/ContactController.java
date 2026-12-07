package com.platform.modules.contact;

import com.platform.modules.contact.dto.ContactRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Fale Conosco — endpoints públicos (envio de mensagem e lista de temas). */
@RestController
@RequestMapping("/api/contact")
@RequiredArgsConstructor
@Tag(name = "Contact", description = "Fale Conosco (público)")
public class ContactController {

    private final ContactService contactService;

    @GetMapping("/topics")
    @Operation(summary = "Listar temas disponíveis no formulário de contato")
    public ResponseEntity<List<String>> topics() {
        return ResponseEntity.ok(contactService.topics());
    }

    @PostMapping
    @Operation(summary = "Enviar mensagem de Fale Conosco")
    public ResponseEntity<Map<String, Boolean>> submit(
        @Valid @RequestBody ContactRequest request,
        @AuthenticationPrincipal UserDetails userDetails
    ) {
        // userDetails só existe se um JWT válido foi enviado (a rota é pública).
        contactService.submit(request, userDetails != null ? userDetails.getUsername() : null);
        return ResponseEntity.ok(Map.of("sent", true));
    }
}
