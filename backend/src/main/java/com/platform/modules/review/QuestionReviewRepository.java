package com.platform.modules.review;

import com.platform.modules.review.entity.QuestionReview;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QuestionReviewRepository extends JpaRepository<QuestionReview, UUID> {

    Optional<QuestionReview> findByUserIdAndQuestionId(UUID userId, UUID questionId);

    /** Total de questões na fila (não dominadas). */
    long countByUserIdAndMasteredAtIsNull(UUID userId);

    /** Quantas estão vencidas (due) agora. */
    long countByUserIdAndMasteredAtIsNullAndNextDueAtLessThanEqual(UUID userId, Instant now);

    /** Próximas questões vencidas, da mais antiga para a mais nova. */
    List<QuestionReview> findByUserIdAndMasteredAtIsNullAndNextDueAtLessThanEqualOrderByNextDueAtAsc(
        UUID userId, Instant now, Pageable pageable);
}
