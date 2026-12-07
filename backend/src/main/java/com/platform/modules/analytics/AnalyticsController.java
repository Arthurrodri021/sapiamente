package com.platform.modules.analytics;

import com.platform.modules.analytics.dto.TrackEventsRequest;
import com.platform.modules.platformaccess.ClientPlatform;
import com.platform.shared.security.ClientCountry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Coleta de eventos de uso (público: visitantes também contam, para o funil antes do cadastro).
 * Com token válido, o evento fica ligado à conta. Rate-limited por cliente.
 */
@RestController
@RequestMapping("/api/events")
@RequiredArgsConstructor
@Tag(name = "Eventos de uso", description = "Medição de uso (só com consentimento de cookies de medição)")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @PostMapping
    @Operation(summary = "Envia um lote de eventos de uso (até 50)")
    public ResponseEntity<Map<String, Integer>> track(
        @Valid @RequestBody TrackEventsRequest request,
        @AuthenticationPrincipal UserDetails user,
        HttpServletRequest http
    ) {
        int accepted = analyticsService.track(request, user == null ? null : user.getUsername(),
            http.getHeader(ClientPlatform.HEADER), http.getHeader("User-Agent"), ClientCountry.from(http));
        return ResponseEntity.accepted().body(Map.of("accepted", accepted));
    }
}
