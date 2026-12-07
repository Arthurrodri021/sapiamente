package com.platform.modules.dailychallenge;

import com.platform.modules.dailychallenge.entity.DailyChallenge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface DailyChallengeRepository extends JpaRepository<DailyChallenge, LocalDate> {

    /** IDs de todas as questões que já saíram em algum desafio diário — para não repetir em dias futuros. */
    @Query("SELECT DISTINCT qid FROM DailyChallenge dc JOIN dc.questionIds qid")
    List<UUID> findAllUsedQuestionIds();
}
