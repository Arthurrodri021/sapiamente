package com.platform.modules.exams.repository;

import com.platform.modules.exams.entity.Exam;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ExamRepository extends JpaRepository<Exam, UUID> {

    Page<Exam> findByStatus(String status, Pageable pageable);

    long countByStatus(String status);

    boolean existsByExamCode(String examCode);

    Optional<Exam> findByExamCode(String examCode);

    /** Listagem admin de todas as provas com busca (nome/código) e filtro de status opcionais. */
    @Query("SELECT e FROM Exam e WHERE " +
           "(:q = '' OR LOWER(e.name) LIKE LOWER(CONCAT('%', :q, '%')) " +
           "        OR LOWER(e.examCode) LIKE LOWER(CONCAT('%', :q, '%'))) " +
           "AND (:status = '' OR e.status = :status) " +
           "ORDER BY e.createdAt DESC")
    List<Exam> findForAdmin(@Param("q") String q, @Param("status") String status);
}
