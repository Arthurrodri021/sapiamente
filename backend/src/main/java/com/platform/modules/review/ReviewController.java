package com.platform.modules.review;

import com.platform.modules.review.dto.ReviewAnswerResponse;
import com.platform.modules.review.dto.ReviewQuestionsResponse;
import com.platform.modules.review.dto.ReviewSummaryResponse;
import com.platform.modules.review.dto.SubmitReviewAnswerRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/review")
@RequiredArgsConstructor
@Tag(name = "Review", description = "Revisar meus erros (repetição espaçada)")
public class ReviewController {

    private final ReviewService reviewService;

    @GetMapping("/summary")
    @Operation(summary = "Contagem de questões na fila de revisão (vencidas + total)")
    public ResponseEntity<ReviewSummaryResponse> summary(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok(reviewService.getSummary(user.getUsername()));
    }

    @GetMapping("/next")
    @Operation(summary = "Próximas questões vencidas para revisar (sem gabarito)")
    public ResponseEntity<ReviewQuestionsResponse> next(
        @AuthenticationPrincipal UserDetails user,
        @RequestParam(defaultValue = "20") int limit
    ) {
        return ResponseEntity.ok(reviewService.getNext(user.getUsername(), limit));
    }

    @PostMapping("/{questionId}/answer")
    @Operation(summary = "Responder uma questão da revisão — retorna gabarito + comentário e atualiza a caixa")
    public ResponseEntity<ReviewAnswerResponse> answer(
        @AuthenticationPrincipal UserDetails user,
        @PathVariable String questionId,
        @RequestBody(required = false) SubmitReviewAnswerRequest request
    ) {
        return ResponseEntity.ok(reviewService.answer(user.getUsername(), questionId, request));
    }
}
