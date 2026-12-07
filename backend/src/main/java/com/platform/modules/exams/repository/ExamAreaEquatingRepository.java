package com.platform.modules.exams.repository;

import com.platform.modules.exams.entity.ExamAreaEquating;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Coeficientes de equalização da nota TRI por prova × área. */
public interface ExamAreaEquatingRepository extends JpaRepository<ExamAreaEquating, UUID> {

    List<ExamAreaEquating> findByExamId(UUID examId);

    Optional<ExamAreaEquating> findByExamIdAndArea(UUID examId, String area);
}
