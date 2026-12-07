package com.platform.modules.exams.repository;

import com.platform.modules.exams.entity.QuestionTriParam;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface QuestionTriParamRepository extends JpaRepository<QuestionTriParam, UUID> {

    Optional<QuestionTriParam> findByQuestionId(UUID questionId);

    /** Carrega os parâmetros das questões de uma prova de uma vez (scoring por tentativa). */
    List<QuestionTriParam> findByQuestionIdIn(Collection<UUID> questionIds);

    long countByStatus(String status);

    /** Itens de um status (ex.: CALIBRATED) — base da reclassificação de dificuldade por terços. */
    List<QuestionTriParam> findByStatus(String status);
}
