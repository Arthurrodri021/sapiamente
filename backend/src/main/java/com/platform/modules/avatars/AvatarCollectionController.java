package com.platform.modules.avatars;

import com.platform.modules.avatars.dto.AvatarCollectionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Coleção de ícones (avatares de template) do aluno: liberados, bloqueados e como ganhar. */
@RestController
@RequestMapping("/api/users/me/avatars")
@RequiredArgsConstructor
@Tag(name = "Profile", description = "Perfil do usuário autenticado")
@SecurityRequirement(name = "bearerAuth")
public class AvatarCollectionController {

    private final AvatarCollectionService avatarCollectionService;

    @GetMapping
    @Operation(summary = "Coleção de ícones do aluno (liberados e bloqueados)")
    public ResponseEntity<AvatarCollectionResponse> collection(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(avatarCollectionService.getCollection(user.getUsername()));
    }
}
