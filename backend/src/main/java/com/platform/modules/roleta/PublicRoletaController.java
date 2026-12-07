package com.platform.modules.roleta;

import com.platform.modules.roleta.dto.PublicAnswerRequest;
import com.platform.modules.roleta.dto.PublicAnswerResponse;
import com.platform.modules.roleta.dto.PublicTrilhaSubject;
import com.platform.modules.roleta.dto.TrilhaQuestionsResponse;
import com.platform.shared.security.EncryptedResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Endpoints públicos da roleta guest (sem autenticação). Permitem que um visitante
 * experimente algumas questões antes de se cadastrar. Sem sessão, XP, moedas ou vidas.
 */
@RestController
@RequestMapping("/api/public/roleta")
@RequiredArgsConstructor
@Tag(name = "Roleta Guest", description = "Amostra pública da roleta para visitantes não autenticados")
public class PublicRoletaController {

    private final PublicRoletaService publicRoletaService;

    @GetMapping("/subjects")
    @Operation(summary = "Disciplinas disponíveis na Trilha pública (seleção sem login)")
    public ResponseEntity<List<PublicTrilhaSubject>> getSubjects() {
        return ResponseEntity.ok(publicRoletaService.getSubjects());
    }

    @GetMapping("/questions")
    @Operation(summary = "Lote de questões da amostra guest (sem gabarito)")
    @EncryptedResponse
    public ResponseEntity<TrilhaQuestionsResponse> getQuestions(
        @RequestParam(defaultValue = "10") int limit
    ) {
        return ResponseEntity.ok(publicRoletaService.getGuestQuestions(limit));
    }

    @PostMapping("/answer")
    @Operation(summary = "Valida uma resposta guest no servidor")
    public ResponseEntity<PublicAnswerResponse> checkAnswer(
        @RequestBody PublicAnswerRequest request
    ) {
        return ResponseEntity.ok(publicRoletaService.checkAnswer(request));
    }
}
