package com.platform.modules.exams.repository;

import com.platform.modules.exams.entity.ExamAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, UUID> {

    /**
     * Métricas agregadas por prova (admin): por examId →
     * [examId, total de tentativas, usuários distintos, concluídas, % média das concluídas].
     */
    @Query("SELECT a.examId, COUNT(a), COUNT(DISTINCT a.userId), " +
           "SUM(CASE WHEN a.status = 'FINISHED' THEN 1 ELSE 0 END), " +
           "AVG(CASE WHEN a.status = 'FINISHED' THEN a.percentage ELSE NULL END) " +
           "FROM ExamAttempt a WHERE a.examId IS NOT NULL GROUP BY a.examId")
    List<Object[]> aggregateMetricsByExam();

    /** Datas de início (acessos) de uma prova a partir de um corte — agrupadas por dia no serviço. */
    @Query("SELECT a.startedAt FROM ExamAttempt a WHERE a.examId = :examId AND a.startedAt >= :since")
    List<Instant> findStartedAtByExamSince(@Param("examId") UUID examId, @Param("since") Instant since);

    /** Simulados finalizados desde uma data (conquista Maratonista: 5 em 7 dias). */
    long countByUserIdAndStatusAndFinishedAtAfter(UUID userId, String status, Instant since);

    List<ExamAttempt> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<ExamAttempt> findByUserIdAndStatusOrderByCreatedAtDesc(UUID userId, String status);

    List<ExamAttempt> findTop5ByUserIdAndStatusOrderByFinishedAtDesc(UUID userId, String status);

    List<ExamAttempt> findTop20ByUserIdAndStatusOrderByFinishedAtAsc(UUID userId, String status);

    List<ExamAttempt> findByUserIdAndStatusOrderByFinishedAtAsc(UUID userId, String status);

    long countByUserIdAndStatus(UUID userId, String status);

    Optional<ExamAttempt> findFirstByUserIdAndExamIdAndStatus(UUID userId, UUID examId, String status);

    @Query("SELECT COALESCE(AVG(a.percentage), 0.0) FROM ExamAttempt a WHERE a.userId = :userId AND a.status = :status")
    Double findAveragePercentageByUserIdAndStatus(@Param("userId") UUID userId, @Param("status") String status);

    /** Tentativas iniciadas desde uma data (dashboard admin: hoje/semana). */
    long countByStartedAtAfter(Instant since);

    /** Usuários ativos (com tentativa) desde uma data — DAU real do dia (dashboard admin). */
    @Query("SELECT COUNT(DISTINCT a.userId) FROM ExamAttempt a WHERE a.startedAt >= :since")
    long countDistinctActiveUsersSince(@Param("since") Instant since);

    /** Usuários com ao menos um simulado concluído desde uma data (e-mail de evolução: candidatos). */
    @Query("SELECT DISTINCT a.userId FROM ExamAttempt a WHERE a.status = 'FINISHED' AND a.finishedAt >= :since")
    List<UUID> findDistinctUserIdsWithFinishedAttemptsSince(@Param("since") Instant since);

    /** % média das tentativas concluídas por um usuário desde uma data (e-mail de evolução). */
    @Query("SELECT COALESCE(AVG(a.percentage), 0.0) FROM ExamAttempt a " +
           "WHERE a.userId = :userId AND a.status = 'FINISHED' AND a.finishedAt >= :since")
    Double findAveragePercentageByUserIdSince(@Param("userId") UUID userId, @Param("since") Instant since);

    /**
     * Remove todas as tentativas de uma prova; a cascata do banco (attempt_answers → exam_attempts,
     * ON DELETE CASCADE) apaga junto as respostas. Usado ao excluir/substituir uma prova jogada.
     */
    @Modifying
    @Query(value = "DELETE FROM exam_attempts WHERE exam_id = :examId", nativeQuery = true)
    void deleteByExamId(@Param("examId") UUID examId);
}
