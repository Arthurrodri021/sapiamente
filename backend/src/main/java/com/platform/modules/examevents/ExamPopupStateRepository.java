package com.platform.modules.examevents;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ExamPopupStateRepository extends JpaRepository<ExamPopupState, UUID> {
}
