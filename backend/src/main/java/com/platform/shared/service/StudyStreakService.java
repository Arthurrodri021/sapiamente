package com.platform.shared.service;

import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.repository.UserProgressRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conta o dia de estudo na ofensiva assim que o aluno responde uma questão — em qualquer dinâmica
 * (Trilha, Simulado, Desafio do Dia, Morte Súbita, Maratona, Revisar meus erros).
 *
 * <p>Antes a ofensiva só subia ao FINALIZAR uma sessão: quem respondia na Trilha e saía sem encerrar,
 * ou jogava Morte Súbita/Maratona/Revisão, estudava e não pontuava o dia. Barato a partir da 2ª
 * chamada do dia ({@link XpService#updateStreak} retorna sem tocar no banco).
 */
@Service
@RequiredArgsConstructor
public class StudyStreakService {

    private final UserProgressRepository userProgressRepository;
    private final XpService xpService;
    private final ChallengeProgressService challengeProgressService;

    @Transactional
    public void recordStudy(User user) {
        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());
        if (!xpService.updateStreak(user, progress)) return; // já contou hoje
        userProgressRepository.save(progress);
        // Meta do aluno: ofensiva diária (KEEP_STREAK).
        challengeProgressService.reachedDailyStreak(user.getId(), progress.getStreakDays());
    }
}
