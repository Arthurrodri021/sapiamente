package com.platform.modules.roleta.repository;

import com.platform.modules.roleta.entity.RoletaSessionAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RoletaSessionAnswerRepository extends JpaRepository<RoletaSessionAnswer, UUID> {

    List<RoletaSessionAnswer> findBySessionId(UUID sessionId);

    /** Antifraude: a mesma questão não pode ser respondida duas vezes na mesma sessão (anti-replay). */
    boolean existsBySessionIdAndQuestionId(UUID sessionId, UUID questionId);

    /** Remove respostas da roleta que referenciam uma questão (FK RESTRICT ao excluí-la). */
    @Modifying
    @Query("DELETE FROM RoletaSessionAnswer rsa WHERE rsa.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") UUID questionId);

    /** Remove as respostas da roleta que referenciam questões de uma prova (excluir/substituir prova). */
    @Modifying
    @Query(value = "DELETE FROM roleta_session_answers WHERE question_id IN "
        + "(SELECT question_id FROM questions WHERE exam_id = :examId)", nativeQuery = true)
    void deleteByExamId(@Param("examId") UUID examId);

    @Query("SELECT DISTINCT rsa.questionId FROM RoletaSessionAnswer rsa WHERE rsa.sessionId = :sessionId")
    List<UUID> findUsedQuestionIds(@Param("sessionId") UUID sessionId);

    /**
     * Questões distintas respondidas no CICLO ATUAL da trilha (sessões a partir do último
     * {@code cycle_start}) — base do "% concluído". Ver V92.
     */
    @Query(value = """
        SELECT COUNT(DISTINCT rsa.question_id)
        FROM roleta_session_answers rsa
        JOIN roleta_sessions rs ON rsa.session_id = rs.id
        WHERE rs.user_id = :userId AND rs.trilha_id = :trilhaId
          AND NOT EXISTS (
              SELECT 1 FROM roleta_sessions c
              WHERE c.user_id = rs.user_id AND c.trilha_id = rs.trilha_id
                AND c.cycle_start = TRUE AND c.started_at > rs.started_at)
        """, nativeQuery = true)
    long countDistinctQuestionsForUserAndTrilha(@Param("userId") UUID userId, @Param("trilhaId") String trilhaId);

    /** Questões já respondidas no CICLO ATUAL da trilha (ignora ciclos anteriores — ver V92). */
    @Query("""
        SELECT DISTINCT rsa.questionId FROM RoletaSessionAnswer rsa
        WHERE rsa.sessionId IN (
            SELECT rs.id FROM RoletaSession rs
            WHERE rs.userId = :userId AND rs.trilhaId = :trilhaId
              AND NOT EXISTS (
                  SELECT c.id FROM RoletaSession c
                  WHERE c.userId = rs.userId AND c.trilhaId = rs.trilhaId
                    AND c.cycleStart = true AND c.startedAt > rs.startedAt))
        """)
    List<UUID> findAllAnsweredQuestionIdsForUserAndTrilha(@Param("userId") UUID userId, @Param("trilhaId") String trilhaId);

    // ── Conquistas ──────────────────────────────────────────────────────────────

    @Query("SELECT COUNT(rsa.id) FROM RoletaSessionAnswer rsa WHERE rsa.sessionId IN (SELECT rs.id FROM RoletaSession rs WHERE rs.userId = :userId)")
    long countAnswersByUserId(@Param("userId") UUID userId);

    @Query("""
        SELECT DISTINCT q.subject FROM RoletaSessionAnswer rsa
        JOIN Question q ON q.questionId = rsa.questionId
        WHERE rsa.sessionId IN (SELECT rs.id FROM RoletaSession rs WHERE rs.userId = :userId)
          AND q.subject IS NOT NULL
        """)
    List<String> findDistinctSubjectsAnsweredByUserId(@Param("userId") UUID userId);

    /** Desempenho por disciplina do usuário na roleta: [subject, respondidas, acertos] (#9). */
    @Query("""
        SELECT q.subject, COUNT(rsa.id), SUM(CASE WHEN rsa.correct = true THEN 1 ELSE 0 END)
        FROM RoletaSessionAnswer rsa
        JOIN Question q ON q.questionId = rsa.questionId
        WHERE rsa.sessionId IN (SELECT rs.id FROM RoletaSession rs WHERE rs.userId = :userId)
          AND q.subject IS NOT NULL AND q.subject <> ''
        GROUP BY q.subject
        """)
    List<Object[]> findSubjectStatsForUser(@Param("userId") UUID userId);
}
