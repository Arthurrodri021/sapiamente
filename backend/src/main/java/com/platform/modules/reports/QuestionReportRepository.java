package com.platform.modules.reports;

import com.platform.modules.reports.entity.QuestionReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface QuestionReportRepository extends JpaRepository<QuestionReport, UUID> {

    Optional<QuestionReport> findByQuestionIdAndUserId(UUID questionId, UUID userId);

    List<QuestionReport> findByStatusOrderByCreatedAtDesc(String status);

    /** Denúncias de uma questão num dado status (detalhe da fila: motivos + comentários). */
    List<QuestionReport> findByQuestionIdAndStatusOrderByCreatedAtDesc(UUID questionId, String status);

    long countByStatus(String status);

    /** Marca como RESOLVED todas as denúncias abertas de uma questão (ação "Revisar"). */
    @Modifying
    @Query("UPDATE QuestionReport r SET r.status = 'RESOLVED', r.resolvedAt = :now "
        + "WHERE r.questionId = :questionId AND r.status = 'OPEN'")
    int resolveOpenByQuestionId(@Param("questionId") UUID questionId, @Param("now") java.time.Instant now);
}
