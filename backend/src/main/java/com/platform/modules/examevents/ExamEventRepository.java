package com.platform.modules.examevents;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ExamEventRepository extends JpaRepository<ExamEvent, UUID> {

    /** Provas ativas a partir de uma data (inclusive), da mais próxima para a mais distante. */
    List<ExamEvent> findByActiveTrueAndEventDateGreaterThanEqualOrderByEventDateAscNameAsc(LocalDate from);

    /** Todas as provas, mais recentes no fim (tela do admin). */
    List<ExamEvent> findAllByOrderByEventDateAscNameAsc();
}
