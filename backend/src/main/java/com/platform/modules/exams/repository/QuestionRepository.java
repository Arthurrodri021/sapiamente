package com.platform.modules.exams.repository;

import com.platform.modules.exams.entity.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface QuestionRepository extends JpaRepository<Question, UUID> {

    // Ordem da prova (position), com fallback para question_code nas provas antigas sem posição.
    @Query("SELECT q FROM Question q WHERE q.examId = :examId ORDER BY q.position ASC NULLS LAST, q.questionCode ASC")
    List<Question> findByExamIdOrdered(@Param("examId") UUID examId);

    /** Casa os itens dos microdados (CO_ITEM) com as questões pelo código (import TRI). */
    List<Question> findByQuestionCodeIn(Collection<String> questionCodes);

    /** Casa os itens dos microdados (CO_ITEM) pelo campo co_item (import TRI — via novo campo). */
    List<Question> findByCoItemIn(Collection<String> coItems);

    @Query("SELECT q FROM Question q LEFT JOIN FETCH q.options WHERE q.questionId = :id")
    Optional<Question> findWithOptionsById(@Param("id") UUID id);

    @Query("SELECT COUNT(q) FROM Question q WHERE q.examId = :examId")
    long countByExamId(@Param("examId") UUID examId);

    @Query("SELECT DISTINCT q.subject FROM Question q WHERE q.subject IS NOT NULL AND q.subject <> '' ORDER BY q.subject ASC")
    List<String> findDistinctSubjects();

    /** Famílias de prova (exam_type) com conteúdo de escolha única — usado p/ saber quais seções têm trilhas. */
    @Query("SELECT DISTINCT e.examType FROM Question q, Exam e " +
           "WHERE e.examId = q.examId AND e.status = 'PUBLISHED' AND q.questionType <> 'multiple' " +
           "AND e.examType IS NOT NULL AND e.examType <> ''")
    List<String> findDistinctExamTypes();

    // Roleta/Trilha: só questões de escolha única (a roleta não suporta múltipla escolha) de provas
    // PUBLICADAS — prova em DRAFT ainda não foi revisada e não pode aparecer para o aluno.
    @Query("SELECT COUNT(q) FROM Question q WHERE q.subject = :subject AND q.questionType <> 'multiple' AND q.examId IN (SELECT pe.examId FROM Exam pe WHERE pe.status = 'PUBLISHED')")
    long countBySubject(@Param("subject") String subject);

    /** Roleta: questões da disciplina para servir — só escolha única (múltipla não é suportada na roleta). */
    @Query("SELECT q FROM Question q LEFT JOIN FETCH q.options WHERE q.subject = :subject AND q.questionType <> 'multiple' " +
           "AND q.examId IN (SELECT pe.examId FROM Exam pe WHERE pe.status = 'PUBLISHED') ORDER BY q.questionCode ASC")
    List<Question> findBySubjectWithOptions(@Param("subject") String subject);

    /** Famílias de prova (exam_type) das questões de uma disciplina — para o filtro "Prova" da Roleta (só escolha única). */
    @Query("SELECT DISTINCT e.examType FROM Question q, Exam e " +
           "WHERE e.examId = q.examId AND e.status = 'PUBLISHED' AND q.subject = :subject AND q.questionType <> 'multiple' " +
           "AND e.examType IS NOT NULL AND e.examType <> '' ORDER BY e.examType ASC")
    List<String> findDistinctExamTypesBySubject(@Param("subject") String subject);

    /** Contagem de questões por dificuldade numa disciplina (Roleta, só escolha única) — pares [difficulty, count]. */
    @Query("SELECT q.difficulty, COUNT(q) FROM Question q WHERE q.subject = :subject AND q.questionType <> 'multiple' " +
           "AND q.examId IN (SELECT pe.examId FROM Exam pe WHERE pe.status = 'PUBLISHED') GROUP BY q.difficulty")
    List<Object[]> countDifficultiesBySubject(@Param("subject") String subject);

    // ── Trilha Infinita: por FAMÍLIA de prova (exam_type), todas as matérias e dificuldades (escolha única). ──

    /** Total de questões de um tipo de prova (todas as matérias/dificuldades, só escolha única). */
    @Query("SELECT COUNT(q) FROM Question q WHERE q.questionType <> 'multiple' " +
           "AND q.examId IN (SELECT e.examId FROM Exam e WHERE e.examType = :examType AND e.status = 'PUBLISHED')")
    long countByExamType(@Param("examType") String examType);

    /** Questões de um tipo de prova para servir na Trilha Infinita (com alternativas, só escolha única). */
    @Query("SELECT DISTINCT q FROM Question q LEFT JOIN FETCH q.options " +
           "WHERE q.questionType <> 'multiple' " +
           "AND q.examId IN (SELECT e.examId FROM Exam e WHERE e.examType = :examType AND e.status = 'PUBLISHED') " +
           "ORDER BY q.questionCode ASC")
    List<Question> findByExamTypeWithOptions(@Param("examType") String examType);

    /** Contagem por dificuldade de um tipo de prova (só escolha única) — pares [difficulty, count]. */
    @Query("SELECT q.difficulty, COUNT(q) FROM Question q WHERE q.questionType <> 'multiple' " +
           "AND q.examId IN (SELECT e.examId FROM Exam e WHERE e.examType = :examType AND e.status = 'PUBLISHED') GROUP BY q.difficulty")
    List<Object[]> countDifficultiesByExamType(@Param("examType") String examType);
    @Query("SELECT DISTINCT q FROM Question q LEFT JOIN FETCH q.options WHERE q.examId = :examId ORDER BY q.position ASC NULLS LAST, q.questionCode ASC")
    List<Question> findByExamIdWithOptions(@Param("examId") UUID examId);

    /** IDs de questões de escolha única de provas PUBLICADAS — amostra pública (roleta guest). */
    @Query("SELECT q.questionId FROM Question q, Exam e " +
           "WHERE e.examId = q.examId AND e.status = 'PUBLISHED' " +
           "AND q.questionType <> 'multiple' AND q.statement IS NOT NULL AND q.statement <> ''")
    List<UUID> findPublishedSingleChoiceIds();

    /** Carrega um conjunto de questões (com alternativas) por id — usado após sortear a amostra pública. */
    @Query("SELECT DISTINCT q FROM Question q LEFT JOIN FETCH q.options WHERE q.questionId IN :ids")
    List<Question> findWithOptionsByIds(@Param("ids") Collection<UUID> ids);

    /** Disciplinas com questões publicadas de escolha única — seletor de trilha do visitante (sem login). */
    @Query("SELECT DISTINCT q.subject FROM Question q, Exam e " +
           "WHERE e.examId = q.examId AND e.status = 'PUBLISHED' " +
           "AND q.questionType <> 'multiple' AND q.subject IS NOT NULL AND q.subject <> '' " +
           "ORDER BY q.subject ASC")
    List<String> findPublishedDistinctSubjects();

    /** Contagem de questões publicadas de escolha única por disciplina — card da trilha do visitante. */
    @Query("SELECT COUNT(q) FROM Question q, Exam e " +
           "WHERE e.examId = q.examId AND e.status = 'PUBLISHED' " +
           "AND q.questionType <> 'multiple' AND q.subject = :subject")
    long countPublishedBySubject(@Param("subject") String subject);

    /** IDs de questões single-choice PUBLICADAS de uma dificuldade — Morte Súbita (progressão de nível). */
    @Query("SELECT q.questionId FROM Question q, Exam e " +
           "WHERE e.examId = q.examId AND e.status = 'PUBLISHED' " +
           "AND q.questionType <> 'multiple' AND q.statement IS NOT NULL AND q.statement <> '' " +
           "AND q.difficulty = :difficulty")
    List<UUID> findPublishedSingleChoiceIdsByDifficulty(@Param("difficulty") String difficulty);

    /** Roleta gerenciada (modo TAGS): questões de escolha única que têm qualquer uma das tags. */
    @Query("SELECT DISTINCT q FROM Question q LEFT JOIN FETCH q.options JOIN q.tags tg " +
           "WHERE tg IN :tags AND q.questionType <> 'multiple' AND q.examId IN (SELECT pe.examId FROM Exam pe WHERE pe.status = 'PUBLISHED')")
    List<Question> findByTagsWithOptions(@Param("tags") Collection<String> tags);

    /** Picker do admin: questões de escolha única filtradas por disciplina/tag/trecho do enunciado. */
    @Query("SELECT DISTINCT q FROM Question q LEFT JOIN q.tags tg WHERE q.questionType <> 'multiple' " +
           "AND (:subject = '' OR LOWER(q.subject) LIKE LOWER(CONCAT('%', :subject, '%'))) " +
           "AND (:tag = '' OR LOWER(tg) LIKE LOWER(CONCAT('%', :tag, '%'))) " +
           "AND (:q = '' OR LOWER(q.statement) LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "ORDER BY q.questionCode ASC")
    List<Question> searchSingleChoiceForPicker(@Param("subject") String subject,
                                               @Param("tag") String tag,
                                               @Param("q") String q);

    /** Status e família da prova de uma questão: [status, examType] — checagem de pertença à Trilha. */
    @Query("SELECT e.status, e.examType FROM Question q, Exam e WHERE e.examId = q.examId AND q.questionId = :id")
    List<Object[]> findExamStatusAndTypeByQuestionId(@Param("id") UUID id);
}
