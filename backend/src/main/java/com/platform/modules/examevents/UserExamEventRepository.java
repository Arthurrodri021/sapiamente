package com.platform.modules.examevents;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface UserExamEventRepository extends JpaRepository<UserExamEvent, UUID> {

    List<UserExamEvent> findByUserId(UUID userId);

    /** Quem marcou uma prova (lembrete "prova chegando"). */
    List<UserExamEvent> findByExamEventId(UUID examEventId);

    long countByExamEventId(UUID examEventId);

    @Modifying
    @Query("DELETE FROM UserExamEvent u WHERE u.userId = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
