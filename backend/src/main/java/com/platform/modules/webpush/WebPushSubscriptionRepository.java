package com.platform.modules.webpush;

import com.platform.modules.webpush.dto.StreakAtRiskCandidate;
import com.platform.modules.webpush.entity.WebPushSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WebPushSubscriptionRepository extends JpaRepository<WebPushSubscription, UUID> {

    /** O endpoint identifica o navegador — chave do upsert. */
    Optional<WebPushSubscription> findByEndpoint(String endpoint);

    /** Todas as assinaturas (navegadores) de um usuário. */
    List<WebPushSubscription> findByUserId(UUID userId);

    /**
     * "Ofensiva em risco": usuários com push ativo, conta não suspensa, ofensiva > 0 e cujo último
     * estudo foi ONTEM (ainda não estudaram hoje; se fosse antes de ontem a ofensiva já quebrou —
     * mesma regra de {@code XpService.effectiveStreak}).
     */
    @Query("select new com.platform.modules.webpush.dto.StreakAtRiskCandidate(p.user.id, p.streakDays) "
        + "from UserProgress p "
        + "where p.streakDays > 0 and p.lastStudyDate = :yesterday "
        + "and p.user.status <> 'INACTIVE' "
        + "and p.user.id in (select s.userId from WebPushSubscription s)")
    List<StreakAtRiskCandidate> findStreakAtRiskWithSubscription(@Param("yesterday") LocalDate yesterday);

    /** Usuários com push ativo (conta não suspensa) que ainda não concluíram o Desafio do Dia da data. */
    @Query("select distinct s.userId from WebPushSubscription s "
        + "where s.userId in (select u.id from User u where u.status <> 'INACTIVE') "
        + "and s.userId not in (select a.userId from DailyChallengeAttempt a "
        + "                     where a.challengeDate = :date and a.finishedAt is not null)")
    List<UUID> findSubscribedUserIdsWithoutFinishedDailyChallenge(@Param("date") LocalDate date);
}
