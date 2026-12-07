package com.platform.modules.exams.repository;

import com.platform.modules.exams.entity.AttemptAnswer;
import org.springframework.data.domain.Pageable;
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
public interface AttemptAnswerRepository extends JpaRepository<AttemptAnswer, UUID> {

    Optional<AttemptAnswer> findByAttemptIdAndQuestionId(UUID attemptId, UUID questionId);

    /** Remove respostas que referenciam uma questão (necessário para excluí-la — FK RESTRICT). */
    @Modifying
    @Query("DELETE FROM AttemptAnswer aa WHERE aa.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") UUID questionId);

    List<AttemptAnswer> findByAttemptId(UUID attemptId);

    int countByAttemptIdAndCorrect(UUID attemptId, boolean correct);

    int countByAttemptId(UUID attemptId);

    @Query("""
        SELECT q.subject
        FROM AttemptAnswer aa
        JOIN Question q ON q.questionId = aa.questionId
        JOIN ExamAttempt ea ON ea.id = aa.attemptId
        WHERE ea.userId = :userId
          AND ea.status = 'FINISHED'
          AND q.subject IS NOT NULL
        GROUP BY q.subject
        ORDER BY SUM(CASE WHEN aa.correct = TRUE THEN 1.0 ELSE 0.0 END) / COUNT(aa.id) DESC
        """)
    List<String> findSubjectsOrderedByAccuracy(@Param("userId") UUID userId, Pageable pageable);

    @Query("""
        SELECT q.subject
        FROM AttemptAnswer aa
        JOIN Question q ON q.questionId = aa.questionId
        JOIN ExamAttempt ea ON ea.id = aa.attemptId
        WHERE ea.userId = :userId
          AND ea.status = 'FINISHED'
          AND q.subject IS NOT NULL
        GROUP BY q.subject
        HAVING COUNT(aa.id) >= 3
        ORDER BY SUM(CASE WHEN aa.correct = TRUE THEN 1.0 ELSE 0.0 END) / COUNT(aa.id) ASC
        """)
    List<String> findWeakSubjects(@Param("userId") UUID userId, Pageable pageable);

    @Query("""
        SELECT q.subject,
               COUNT(aa.id),
               SUM(CASE WHEN aa.correct = TRUE THEN 1 ELSE 0 END)
        FROM AttemptAnswer aa
        JOIN Question q ON q.questionId = aa.questionId
        WHERE aa.attemptId = :attemptId
          AND q.subject IS NOT NULL
        GROUP BY q.subject
        ORDER BY q.subject
        """)
    List<Object[]> findSubjectStatsByAttemptId(@Param("attemptId") UUID attemptId);

    @Query("SELECT COALESCE(SUM(aa.timeSpentSeconds), 0) FROM AttemptAnswer aa WHERE aa.attemptId = :attemptId")
    Long sumTimeSpentByAttemptId(@Param("attemptId") UUID attemptId);

    // ── Conquistas ──────────────────────────────────────────────────────────────

    @Query("SELECT COUNT(aa.id) FROM AttemptAnswer aa JOIN ExamAttempt ea ON ea.id = aa.attemptId WHERE ea.userId = :userId")
    long countAnswersByUserId(@Param("userId") UUID userId);

    @Query("""
        SELECT COUNT(aa.id) FROM AttemptAnswer aa
        JOIN ExamAttempt ea ON ea.id = aa.attemptId
        WHERE ea.userId = :userId
          AND aa.timeSpentSeconds IS NOT NULL
          AND aa.timeSpentSeconds > 0
          AND aa.timeSpentSeconds < :maxSeconds
        """)
    long countFastAnswersByUserId(@Param("userId") UUID userId, @Param("maxSeconds") int maxSeconds);

    @Query("""
        SELECT DISTINCT q.subject FROM AttemptAnswer aa
        JOIN Question q ON q.questionId = aa.questionId
        JOIN ExamAttempt ea ON ea.id = aa.attemptId
        WHERE ea.userId = :userId AND q.subject IS NOT NULL
        """)
    List<String> findDistinctSubjectsAnsweredByUserId(@Param("userId") UUID userId);

    @Query("""
        SELECT COALESCE(SUM(aa.timeSpentSeconds), 0)
        FROM AttemptAnswer aa
        JOIN ExamAttempt ea ON ea.id = aa.attemptId
        WHERE ea.userId = :userId
          AND ea.status = 'FINISHED'
        """)
    Long sumTimeSpentByUserId(@Param("userId") UUID userId);

    @Query("""
        SELECT AVG(aa.timeSpentSeconds)
        FROM AttemptAnswer aa
        JOIN ExamAttempt ea ON ea.id = aa.attemptId
        WHERE ea.userId = :userId
          AND ea.status = 'FINISHED'
          AND aa.timeSpentSeconds IS NOT NULL
        """)
    Double findAvgTimePerQuestionByUserId(@Param("userId") UUID userId);

    /** Tempo total respondendo desde uma data (e-mail de evolução: tempo estudado no período). */
    @Query("""
        SELECT COALESCE(SUM(aa.timeSpentSeconds), 0)
        FROM AttemptAnswer aa
        JOIN ExamAttempt ea ON ea.id = aa.attemptId
        WHERE ea.userId = :userId
          AND ea.status = 'FINISHED'
          AND ea.finishedAt >= :since
        """)
    Long sumTimeSpentByUserIdSince(@Param("userId") UUID userId, @Param("since") Instant since);

    @Query("""
        SELECT q.difficulty,
               COUNT(aa.id),
               SUM(CASE WHEN aa.correct = TRUE THEN 1 ELSE 0 END)
        FROM AttemptAnswer aa
        JOIN Question q ON q.questionId = aa.questionId
        WHERE aa.attemptId = :attemptId
          AND q.difficulty IS NOT NULL
        GROUP BY q.difficulty
        """)
    List<Object[]> findDifficultyStatsByAttemptId(@Param("attemptId") UUID attemptId);
}
