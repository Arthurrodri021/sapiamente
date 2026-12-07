package com.platform.modules.exams.repository;

import com.platform.modules.exams.entity.QuestionOption;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface QuestionOptionRepository extends JpaRepository<QuestionOption, UUID> {

    /** Todas as alternativas corretas da questão (várias quando múltipla escolha). */
    @Query("SELECT o FROM QuestionOption o WHERE o.question.questionId = :questionId AND o.correct = true ORDER BY o.position ASC")
    List<QuestionOption> findCorrectByQuestionId(@Param("questionId") UUID questionId);

    /** Alternativas da questão em ordem de posição (usado para editar in-place, reaproveitando answer_id). */
    @Query("SELECT o FROM QuestionOption o WHERE o.question.questionId = :questionId ORDER BY o.position ASC")
    List<QuestionOption> findByQuestionIdOrdered(@Param("questionId") UUID questionId);

    @Modifying
    @Query("DELETE FROM QuestionOption o WHERE o.question.questionId = :questionId")
    void deleteByQuestionId(@Param("questionId") UUID questionId);
}
