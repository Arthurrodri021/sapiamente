package com.platform.modules.webpush;

import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * Atalhos de teste do Web Push — só existem no perfil {@code dev} (não sobem em prod/test).
 * <ul>
 *   <li>{@code POST /api/push/dev/test} — manda uma notificação de teste para os navegadores do
 *       usuário logado (sem dedup);</li>
 *   <li>{@code POST /api/push/dev/run/{job}} — roda agora um lembrete agendado
 *       ({@code streak} | {@code daily-challenge}). Respeita preferências e o dedup diário: rodar
 *       de novo no mesmo dia não reenvia (apague a linha de notification_log para repetir).</li>
 * </ul>
 */
@Profile("dev")
@RestController
@RequestMapping("/api/push/dev")
@RequiredArgsConstructor
@Tag(name = "Web Push (dev)", description = "Disparos manuais de teste — só perfil dev")
@SecurityRequirement(name = "bearerAuth")
public class WebPushDevController {

    private final WebPushService webPushService;
    private final PushReminderService pushReminderService;
    private final UserRepository userRepository;

    @PostMapping("/test")
    @Operation(summary = "[dev] Enviar notificação de teste para mim")
    public ResponseEntity<Map<String, Object>> test(@AuthenticationPrincipal UserDetails user) {
        UUID userId = userRepository.findByEmail(user.getUsername())
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"))
            .getId();
        boolean sent = webPushService.send(userId, "TEST", null,
            "Teste de notificação 🔔", "Se você está vendo isto, o Web Push está funcionando.", "/dashboard");
        return ResponseEntity.ok(Map.of("enabled", webPushService.isEnabled(), "sent", sent));
    }

    @PostMapping("/run/{job}")
    @Operation(summary = "[dev] Rodar agora um lembrete agendado: streak | daily-challenge")
    public ResponseEntity<Map<String, Object>> run(@PathVariable String job) {
        int sent = switch (job) {
            case "streak" -> pushReminderService.sendStreakReminders();
            case "daily-challenge" -> pushReminderService.sendDailyChallengeReminders();
            default -> throw BusinessException.badRequest("Job desconhecido: use streak ou daily-challenge");
        };
        return ResponseEntity.ok(Map.of("job", job, "sent", sent));
    }
}
