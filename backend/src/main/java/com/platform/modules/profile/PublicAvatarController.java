package com.platform.modules.profile;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Foto de qualquer usuário por id — público (avatares são imagens de galeria, não sensíveis).
 * Serve o placar/ranking e o cartão de jogador. O avatar do próprio usuário fica em
 * {@code /api/users/me/avatar} (autenticado).
 */
@RestController
@RequestMapping("/api/public/avatars")
@RequiredArgsConstructor
@Tag(name = "Avatar público", description = "Foto de perfil por id (para o ranking)")
public class PublicAvatarController {

    private final UserAvatarRepository userAvatarRepository;

    @GetMapping("/{userId}")
    @Operation(summary = "Foto de perfil de um usuário (404 se não tiver)")
    public ResponseEntity<byte[]> avatar(@PathVariable UUID userId) {
        return userAvatarRepository.findById(userId)
            .<ResponseEntity<byte[]>>map(a -> ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getContentType()))
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .body(a.getData()))
            .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
