package com.platform.modules.reports;

import com.platform.modules.reports.entity.QuestionReportResolution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface QuestionReportResolutionRepository extends JpaRepository<QuestionReportResolution, UUID> {

    /** Histórico de moderação, mais recentes primeiro (teto de segurança). */
    List<QuestionReportResolution> findTop200ByOrderByResolvedAtDesc();
}
