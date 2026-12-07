package com.platform.modules.exams;

import com.platform.shared.service.StudyStreakService;
import com.platform.modules.exams.dto.*;
import com.platform.modules.exams.entity.*;
import com.platform.modules.exams.repository.*;
import com.platform.modules.exams.scoring.*;
import com.platform.modules.exams.scoring.tri.TriEnemScoringService;
import com.platform.modules.ads.AdsService;
import com.platform.modules.challenges.ChallengeProgressService;
import com.platform.modules.review.ReviewService;
import com.platform.shared.coins.CoinService;
import com.platform.shared.entity.User;
import com.platform.shared.entity.UserProgress;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.plan.PlanResolverService;
import com.platform.shared.repository.UserProgressRepository;
import com.platform.shared.repository.UserRepository;
import com.platform.shared.service.AchievementEngine;
import com.platform.shared.service.TrailService;
import com.platform.shared.service.UnlockedAchievement;
import com.platform.shared.service.XpService;
import com.platform.shared.settings.SettingKeys;
import com.platform.shared.settings.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
public class AttemptService {

    private final UserRepository userRepository;
    private final UserProgressRepository userProgressRepository;
    private final ExamRepository examRepository;
    private final QuestionRepository questionRepository;
    private final QuestionOptionRepository questionOptionRepository;
    private final ExamAttemptRepository examAttemptRepository;
    private final AttemptAnswerRepository attemptAnswerRepository;
    private final ScoreStrategyFactory scoreStrategyFactory;
    private final XpService xpService;
    private final TrailService trailService;
    private final PlanResolverService planResolver;
    private final CoinService coinService;
    private final SettingsService settingsService;
    private final AchievementEngine achievementEngine;
    private final TriEnemScoringService triScoringService;
    private final ReviewService reviewService;
    private final ChallengeProgressService challengeProgressService;
    private final AdsService adsService;
    private final StudyStreakService studyStreakService;

    @Transactional
    public AttemptStartResponse startAttempt(String examId, String language, String userEmail) {
        return startAttempt(examId, language, false, userEmail);
    }

    /**
     * @param adReward o aluno Free assistiu ao anúncio Premiado (app) para começar sem gastar
     *                 moedas nem voucher — vale só com o Premiado ligado e dentro do limite diário.
     */
    @Transactional
    public AttemptStartResponse startAttempt(String examId, String language, boolean adReward, String userEmail) {
        User user = findUser(userEmail);
        UUID examUuid;
        try {
            examUuid = UUID.fromString(examId);
        } catch (IllegalArgumentException e) {
            throw BusinessException.notFound("Simulado");
        }
        Exam exam = examRepository.findById(examUuid)
            .orElseThrow(() -> BusinessException.notFound("Simulado"));

        String fullTitle = exam.getYear() != null
            ? exam.getName() + " " + exam.getYear()
            : exam.getName();

        // Reaproveita uma tentativa já em andamento deste simulado (não cobra de novo);
        // a língua escolhida na primeira vez é mantida.
        Optional<ExamAttempt> ongoing =
            examAttemptRepository.findFirstByUserIdAndExamIdAndStatus(user.getId(), examUuid, "IN_PROGRESS");

        ExamAttempt attempt;
        if (ongoing.isPresent()) {
            attempt = ongoing.get();
        } else {
            // Só prova PUBLICADA abre tentativa nova (DRAFT/SCHEDULED não foram revisadas/liberadas
            // e não aparecem na lista; antes bastava saber o id). Mesmo 404 de "inexistente", para
            // não confirmar que a prova existe. ADMIN pode testar uma prova antes de publicar.
            if (!"PUBLISHED".equals(exam.getStatus()) && !isAdmin(user)) {
                throw BusinessException.notFound("Simulado");
            }
            // Prova com seleção de língua: valida a escolha ANTES de cobrar (não cobra e falha).
            String selectedLanguage = null;
            long totalQuestions;
            if (exam.isHasLanguageSelection()) {
                selectedLanguage = normalizeForeignLanguage(language);
                String sel = selectedLanguage;
                totalQuestions = questionRepository.findByExamIdOrdered(examUuid).stream()
                    .filter(q -> QuestionLanguageUtil.matchesSelection(q, sel))
                    .count();
            } else {
                totalQuestions = questionRepository.countByExamId(examUuid);
            }

            // Gate econômico: Premium joga de graça; Free que assistiu ao Premiado começa grátis;
            // senão usa um voucher de presente (PD-4), se tiver, ou paga em moedas (402 se sem saldo).
            if (!planResolver.isPremium(user.getId())) {
                UserProgress progress = userProgressRepository.findByUserId(user.getId())
                    .orElseGet(() -> UserProgress.builder().user(user).build());
                if (adReward) {
                    adsService.consumeSimuladoStartReward(user.getId(), examId);
                } else if (progress.getFreeSimuladoVouchers() > 0) {
                    progress.setFreeSimuladoVouchers(progress.getFreeSimuladoVouchers() - 1);
                    userProgressRepository.save(progress);
                } else {
                    int cost = settingsService.getInt(SettingKeys.SIMULADO_FREE_COST_COINS, 150);
                    coinService.debit(progress, cost, CoinService.TYPE_SIMULADO_SPEND, examId);
                }
            }

            int durationSeconds = (exam.getDuration() != null ? exam.getDuration() : 0) * 60;
            attempt = ExamAttempt.builder()
                .userId(user.getId())
                .examId(examUuid)
                .examTitle(fullTitle)
                .totalQuestions((int) totalQuestions)
                .selectedLanguage(selectedLanguage)
                .timeRemainingSeconds(durationSeconds)
                .timerUpdatedAt(Instant.now())
                .timerRunning(true)
                .build();
            attempt = examAttemptRepository.save(attempt);
        }

        return new AttemptStartResponse(
            attempt.getId().toString(),
            examId,
            fullTitle,
            attempt.getStartedAt().toString(),
            attempt.getStatus(),
            attempt.getTotalQuestions(),
            exam.getDuration() != null ? exam.getDuration() : 0
        );
    }

    /** Normaliza a língua estrangeira escolhida pelo aluno para "en"/"es"; 400 se ausente/ inválida. */
    private String normalizeForeignLanguage(String raw) {
        if (raw == null || raw.isBlank()) {
            throw BusinessException.badRequest("Selecione a língua estrangeira (inglês ou espanhol) para iniciar.");
        }
        String l = raw.trim().toLowerCase(java.util.Locale.ROOT);
        return switch (l) {
            case "en", "ingles", "inglês", "english", "ing" -> "en";
            case "es", "espanhol", "spanish", "esp" -> "es";
            default -> throw BusinessException.badRequest("Língua estrangeira inválida: escolha inglês ou espanhol.");
        };
    }

    /**
     * Questões da tentativa, em ordem. Em provas com seleção de língua, filtra para
     * pt_br + a língua escolhida (esconde a outra língua estrangeira). Caso contrário, todas.
     */
    private List<Question> orderedQuestionsForAttempt(ExamAttempt attempt) {
        List<Question> all = questionRepository.findByExamIdOrdered(attempt.getExamId());
        String lang = attempt.getSelectedLanguage();
        if (lang == null || lang.isBlank()) {
            return all;
        }
        return all.stream()
            .filter(q -> QuestionLanguageUtil.matchesSelection(q, lang))
            .toList();
    }

    @Transactional(readOnly = true)
    public QuestionResponse getQuestion(String attemptId, int questionNumber, String userEmail) {
        User user = findUser(userEmail);
        ExamAttempt attempt = findAttemptOwned(attemptId, user.getId());

        if (attempt.getExamId() == null) {
            throw BusinessException.badRequest("Tentativa sem exame associado");
        }
        List<Question> questions = orderedQuestionsForAttempt(attempt);
        if (questionNumber < 1 || questionNumber > questions.size()) {
            throw BusinessException.notFound("Questão " + questionNumber);
        }

        Question question = questions.get(questionNumber - 1);
        // Load options within transaction
        question = questionRepository.findWithOptionsById(question.getQuestionId())
            .orElseThrow(() -> BusinessException.notFound("Questão"));

        boolean showCorrect = "FINISHED".equals(attempt.getStatus());
        var optList = question.getOptions();
        var options = IntStream.range(0, optList.size())
            .mapToObj(i -> {
                var opt = optList.get(i);
                String label = (opt.getLabel() != null && !opt.getLabel().isBlank())
                    ? opt.getLabel()
                    : String.valueOf((char) ('A' + i));
                return new QuestionResponse.OptionResponse(
                    opt.getAnswerId().toString(),
                    label,
                    opt.getStatement(),
                    i,
                    showCorrect && opt.isCorrect(),
                    // Comentário só na revisão (prova finalizada) — não vaza durante o exame.
                    showCorrect ? opt.getComment() : null
                );
            })
            .toList();

        return new QuestionResponse(
            question.getQuestionId().toString(),
            questionNumber,
            question.getStatement(),
            question.getSubject(),
            question.getDifficulty(),
            question.getQuestionType(),
            options
        );
    }

    @Transactional
    public boolean submitAnswer(String attemptId, SubmitAnswerRequest request, String userEmail) {
        User user = findUser(userEmail);
        ExamAttempt attempt = findAttemptOwned(attemptId, user.getId());

        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            throw BusinessException.badRequest("Tentativa não está em andamento");
        }
        // Não aceita respostas após o prazo — o simulado não pode ser feito além do tempo.
        if (timeIsUp(attempt)) {
            throw BusinessException.badRequest("Tempo esgotado — o simulado foi encerrado.");
        }

        UUID questionUuid = UUID.fromString(request.questionId());
        Question question = questionRepository.findWithOptionsById(questionUuid)
            .orElseThrow(() -> BusinessException.notFound("Questão"));

        // A questão deve pertencer ao exame desta tentativa (não aceitar questões de outras provas —
        // evita inflar o conjunto de respostas/metas com questões fora do simulado).
        if (question.getExamId() == null || !question.getExamId().equals(attempt.getExamId())) {
            throw BusinessException.badRequest("Questão não pertence a esta prova.");
        }

        // Conjunto de alternativas marcadas: usa a lista (múltipla) ou o id único (compat).
        Set<UUID> selected = new LinkedHashSet<>();
        if (request.selectedOptionIds() != null) {
            for (String id : request.selectedOptionIds()) {
                if (id != null && !id.isBlank()) selected.add(UUID.fromString(id.trim()));
            }
        }
        if (selected.isEmpty() && request.selectedOptionId() != null && !request.selectedOptionId().isBlank()) {
            selected.add(UUID.fromString(request.selectedOptionId().trim()));
        }
        if (selected.isEmpty()) {
            throw BusinessException.badRequest("Selecione ao menos uma alternativa");
        }

        Set<UUID> validIds = question.getOptions().stream()
            .map(QuestionOption::getAnswerId).collect(Collectors.toSet());
        if (!validIds.containsAll(selected)) {
            throw BusinessException.badRequest("Alternativa não pertence a esta questão");
        }

        Set<UUID> correctIds = question.getOptions().stream()
            .filter(QuestionOption::isCorrect)
            .map(QuestionOption::getAnswerId)
            .collect(Collectors.toSet());

        boolean isMultiple = "multiple".equals(question.getQuestionType());
        boolean isCorrect = isMultiple
            // Múltipla: acerto = marcar exatamente todas as corretas (nem a mais, nem a menos).
            ? !correctIds.isEmpty() && selected.equals(correctIds)
            // Única: exatamente uma marcada e ela é correta.
            : selected.size() == 1 && correctIds.contains(selected.iterator().next());

        UUID primary = selected.iterator().next();
        String csv = selected.stream().map(UUID::toString).collect(Collectors.joining(","));

        AttemptAnswer answer = attemptAnswerRepository
            .findByAttemptIdAndQuestionId(attempt.getId(), questionUuid)
            .map(existing -> {
                existing.setSelectedOptionId(primary);
                existing.setSelectedOptionIds(csv);
                existing.setCorrect(isCorrect);
                existing.setTimeSpentSeconds(request.timeSpentSeconds());
                existing.setAnsweredAt(Instant.now());
                return existing;
            })
            .orElseGet(() -> AttemptAnswer.builder()
                .attemptId(attempt.getId())
                .questionId(questionUuid)
                .selectedOptionId(primary)
                .selectedOptionIds(csv)
                .correct(isCorrect)
                .timeSpentSeconds(request.timeSpentSeconds())
                .build()
            );

        attemptAnswerRepository.save(answer);

        // Revisar meus erros: errou -> entra/reseta na fila de revisão espaçada.
        if (!isCorrect) {
            reviewService.recordWrong(user.getId(), questionUuid, ReviewService.SRC_SIMULADO);
        }

        // Meta do aluno: conta a questão respondida (ANSWER_QUESTIONS), com o subject para
        // os desafios que filtram por conteúdo (disciplina).
        challengeProgressService.answeredQuestion(user.getId(), question.getSubject());
        // Ofensiva: responder já conta o dia de estudo (não só ao finalizar a sessão).
        studyStreakService.recordStudy(user);
        return true;
    }

    @Transactional
    public FinishAttemptResponse finishAttempt(String attemptId, String userEmail) {
        User user = findUser(userEmail);
        ExamAttempt attempt = findAttemptOwned(attemptId, user.getId());

        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            throw BusinessException.badRequest("Tentativa já foi finalizada");
        }
        return finalizeAttempt(attempt, user);
    }

    /**
     * Finaliza a tentativa: calcula nota/desempenho, credita XP/streak/trilha/conquistas e grava
     * FINISHED. Usado tanto pelo encerramento normal quanto pelo automático (tempo esgotado).
     * Pré-condição: a tentativa está IN_PROGRESS (garantido pelo chamador).
     */
    private FinishAttemptResponse finalizeAttempt(ExamAttempt attempt, User user) {
        int correct = attemptAnswerRepository.countByAttemptIdAndCorrect(attempt.getId(), true);
        int total = attempt.getTotalQuestions();
        double percentage = total > 0 ? Math.round((double) correct / total * 10000.0) / 100.0 : 0.0;

        attempt.setStatus("FINISHED");
        attempt.setCorrectAnswers(correct);
        attempt.setPercentage(percentage);
        attempt.setFinishedAt(Instant.now());
        // Congela o cronômetro no encerramento: fixa o tempo restante real e para a contagem,
        // para o "tempo total na prova" ficar estável (inclusive ao reabrir a nota na revisão).
        attempt.setTimeRemainingSeconds(effectiveRemaining(attempt));
        attempt.setTimerRunning(false);
        attempt.setTimerUpdatedAt(Instant.now());
        examAttemptRepository.save(attempt);

        UserProgress progress = userProgressRepository.findByUserId(user.getId())
            .orElseGet(() -> UserProgress.builder().user(user).build());

        int xp = calculateExamXp(attempt.getId());
        xpService.credit(progress, xp, "exam_finish");
        xpService.updateStreak(user, progress);
        trailService.advance(user);

        // Metas do aluno: simulado finalizado (FINISH_SIMULADO) + ofensiva diária (KEEP_STREAK).
        challengeProgressService.finishedSimulado(user.getId());
        challengeProgressService.reachedDailyStreak(user.getId(), progress.getStreakDays());

        // Conquistas: avalia gatilhos de simulado (perfeccionista, ENEM, decolagem, etc.).
        String examType = examRepository.findById(attempt.getExamId())
            .map(Exam::getExamType).orElse(null);
        var unlocked = achievementEngine.onSimuladoFinished(user, progress, examType, percentage);

        return assembleResult(attempt, correct, total, xp, unlocked);
    }

    /**
     * Monta o {@link FinishAttemptResponse} (nota/desempenho/TRI) a partir das respostas já
     * gravadas. É PURO/somente-leitura (não credita XP, streak, trilha, conquistas nem grava a
     * tentativa). Reusado pelo encerramento (com xp/conquistas reais) e pela revisão da nota
     * ({@link #getResult}, com xp=0 e sem conquistas).
     */
    private FinishAttemptResponse assembleResult(ExamAttempt attempt, int correct, int total,
                                                 int xp, List<UnlockedAchievement> unlocked) {
        List<FinishAttemptResponse.SubjectPerformance> subjectPerformance =
            attemptAnswerRepository.findSubjectStatsByAttemptId(attempt.getId()).stream()
                .map(row -> {
                    String subject = (String) row[0];
                    long totalQ = ((Number) row[1]).longValue();
                    long correctQ = ((Number) row[2]).longValue();
                    double pct = totalQ > 0
                        ? Math.round((double) correctQ / totalQ * 10000.0) / 100.0 : 0.0;
                    return new FinishAttemptResponse.SubjectPerformance(
                        subject, (int) totalQ, (int) correctQ, pct);
                })
                .toList();

        Long totalTimeLong = attemptAnswerRepository.sumTimeSpentByAttemptId(attempt.getId());
        long totalTime = totalTimeLong != null ? totalTimeLong : 0L;
        // Média por questão RESPONDIDA (não pelo total da prova): dividir pelo total de questões
        // diluía o tempo quando o aluno respondia só parte do simulado ("contava menos").
        int answered = attemptAnswerRepository.countByAttemptId(attempt.getId());
        int avgTime = answered > 0 ? (int) (totalTime / answered) : 0;

        // Tempo total NA PROVA pelo relógio do servidor (independe do tempo por questão).
        int totalExamTime = (int) totalExamTimeSeconds(attempt);

        FinishAttemptResponse.ScoreDto scoreDto = buildScoreDto(attempt, correct, total);

        // Nota por TRI (uma escala por área): usa parâmetros calibrados (CSV INEP) e, na ausência,
        // parâmetros sintéticos por dificuldade para provas ENEM (estimativa TRI-like, Fase A).
        String triExamType = examRepository.findById(attempt.getExamId()).map(Exam::getExamType).orElse(null);
        List<Question> examQuestions = orderedQuestionsForAttempt(attempt);
        Set<UUID> correctIds = attemptAnswerRepository.findByAttemptId(attempt.getId()).stream()
            .filter(AttemptAnswer::isCorrect)
            .map(AttemptAnswer::getQuestionId)
            .collect(Collectors.toSet());
        FinishAttemptResponse.TriResult triResult = triScoringService.score(examQuestions, correctIds, triExamType);

        return new FinishAttemptResponse(
            attempt.getId().toString(),
            "FINISHED",
            scoreDto,
            subjectPerformance,
            avgTime,
            totalExamTime,
            xp,
            unlocked,
            triResult,
            false
        );
    }

    /**
     * Ofusca os campos de nota (para o plano Free reconsultando depois via {@link #getResult}) —
     * mantém total de questões, tempo e XP (não é sensível), zera/esvazia percentual, acertos,
     * faixa ENEM, desempenho por matéria e nota TRI por área. Marca {@code locked=true}.
     */
    private FinishAttemptResponse redactScore(FinishAttemptResponse r) {
        FinishAttemptResponse.ScoreDto s = r.score();
        FinishAttemptResponse.ScoreDto redactedScore = new FinishAttemptResponse.ScoreDto(
            s.strategy(), 0.0, 0, s.totalQuestions(), false, null, null, "", null);
        return new FinishAttemptResponse(
            r.attemptId(),
            r.status(),
            redactedScore,
            List.of(),
            r.avgTimePerQuestionSeconds(),
            r.totalTimeSeconds(),
            r.xpEarned(),
            r.unlockedAchievements(),
            new FinishAttemptResponse.TriResult(false, List.of()),
            true
        );
    }

    /**
     * Tempo total na prova pelo relógio do servidor. Provas COM prazo: tempo consumido do
     * cronômetro (duração − tempo restante), que exclui pausas e é limitado à duração. Provas
     * SEM prazo: relógio de parede do início ao fim (startedAt → finishedAt).
     */
    private long totalExamTimeSeconds(ExamAttempt attempt) {
        int durationMin = attempt.getExamId() == null ? 0
            : examRepository.findById(attempt.getExamId())
                .map(e -> e.getDuration() != null ? e.getDuration() : 0).orElse(0);
        if (durationMin > 0) {
            long total = (long) durationMin * 60;
            return Math.max(0L, Math.min(total, total - effectiveRemaining(attempt)));
        }
        if (attempt.getStartedAt() != null && attempt.getFinishedAt() != null) {
            return Math.max(0L, Duration.between(attempt.getStartedAt(), attempt.getFinishedAt()).getSeconds());
        }
        return 0L;
    }

    /**
     * Resultado (nota/TRI/desempenho) de uma tentativa JÁ FINALIZADA — somente leitura, para a
     * tela de revisão. Recalcula a mesma nota que o finish retornou (as respostas e os parâmetros
     * TRI não mudam), sem NENHUM efeito colateral (não credita XP/streak/trilha/conquistas). Como
     * xp e conquistas são do momento do encerramento, aqui vêm zerados/vazios.
     *
     * <p>Paywall: plano Free vem com a nota ofuscada de verdade (campos zerados/vazios,
     * {@code locked=true}) — ao contrário da tela de resultado logo após o finish (borrada só no
     * cliente), aqui é reconsulta posterior, então o servidor não entrega o dado.
     */
    @Transactional(readOnly = true)
    public FinishAttemptResponse getResult(String attemptId, String userEmail) {
        User user = findUser(userEmail);
        ExamAttempt attempt = findAttemptOwned(attemptId, user.getId());
        if (!"FINISHED".equals(attempt.getStatus())) {
            throw BusinessException.badRequest("A tentativa ainda não foi finalizada");
        }
        FinishAttemptResponse result = assembleResult(attempt, attempt.getCorrectAnswers(), attempt.getTotalQuestions(),
            0, List.of());
        return canSeeScore(user, attempt) ? result : redactScore(result);
    }

    /**
     * Libera a nota completa de uma tentativa finalizada para o Free que assistiu ao anúncio
     * Premiado (app). Idempotente: já liberada (ou Premium) só devolve o resultado.
     */
    @Transactional
    public FinishAttemptResponse unlockScoreWithAd(String attemptId, String userEmail) {
        User user = findUser(userEmail);
        ExamAttempt attempt = findAttemptOwned(attemptId, user.getId());
        if (!"FINISHED".equals(attempt.getStatus())) {
            throw BusinessException.badRequest("A tentativa ainda não foi finalizada");
        }
        if (!canSeeScore(user, attempt)) {
            adsService.consumeScoreUnlockReward(user.getId(), attemptId);
            attempt.setScoreUnlockedAt(Instant.now());
            examAttemptRepository.save(attempt);
        }
        return assembleResult(attempt, attempt.getCorrectAnswers(), attempt.getTotalQuestions(), 0, List.of());
    }

    /** Premium sempre vê a nota; o Free só quando liberou a tentativa pelo anúncio Premiado. */
    private boolean canSeeScore(User user, ExamAttempt attempt) {
        return attempt.getScoreUnlockedAt() != null || planResolver.isPremium(user.getId());
    }

    /**
     * Lista as tentativas do aluno. Paywall: nas concluídas (FINISHED), plano Free não recebe
     * acertos/percentual reais (zerados) — mesmo bloqueio de {@link #getResult}, para o card da
     * aba "Concluídos" não vazar a nota que a tela de resultado já ofusca.
     */
    @Transactional(readOnly = true)
    public List<AttemptSummaryResponse> listAttempts(String userEmail, String status) {
        User user = findUser(userEmail);
        List<ExamAttempt> attempts = status != null
            ? examAttemptRepository.findByUserIdAndStatusOrderByCreatedAtDesc(user.getId(), status)
            : examAttemptRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        boolean premium = planResolver.isPremium(user.getId());

        return attempts.stream()
            .map(a -> {
                boolean redact = !premium && "FINISHED".equals(a.getStatus()) && a.getScoreUnlockedAt() == null;
                return new AttemptSummaryResponse(
                    a.getId().toString(),
                    a.getExamId() != null ? a.getExamId().toString() : null,
                    a.getExamTitle(),
                    a.getStatus(),
                    a.getTotalQuestions(),
                    attemptAnswerRepository.countByAttemptId(a.getId()),
                    redact ? 0 : a.getCorrectAnswers(),
                    redact ? 0.0 : a.getPercentage(),
                    a.getStartedAt().toString(),
                    a.getFinishedAt() != null ? a.getFinishedAt().toString() : null,
                    a.getTimeRemainingSeconds(),
                    redact
                );
            })
            .toList();
    }

    @Transactional
    public void pauseAttempt(String attemptId, String userEmail) {
        User user = findUser(userEmail);
        ExamAttempt attempt = findAttemptOwned(attemptId, user.getId());

        if (!"IN_PROGRESS".equals(attempt.getStatus())) {
            throw BusinessException.badRequest("Tentativa não está em andamento");
        }

        // Congela: grava o tempo restante real e marca como pausado.
        attempt.setTimeRemainingSeconds(effectiveRemaining(attempt));
        attempt.setTimerUpdatedAt(Instant.now());
        attempt.setTimerRunning(false);
        examAttemptRepository.save(attempt);
    }

    /**
     * (Re)abre a tentativa (iniciar/continuar/F5): calcula o tempo restante real,
     * recoloca a âncora do relógio (checkpoint) e retoma a contagem. Idempotente.
     */
    @Transactional
    public AttemptResumeResponse resumeAttempt(String attemptId, String userEmail) {
        User user = findUser(userEmail);
        ExamAttempt attempt = findAttemptOwned(attemptId, user.getId());

        int durationMin = attempt.getExamId() == null ? 0
            : examRepository.findById(attempt.getExamId())
                .map(e -> e.getDuration() != null ? e.getDuration() : 0).orElse(0);

        if ("FINISHED".equals(attempt.getStatus())) {
            return new AttemptResumeResponse(attemptId, attempt.getExamTitle(),
                attempt.getTotalQuestions(), durationMin, 0, attempt.getStatus());
        }

        // Tempo esgotado enquanto o aluno estava fora (fechou a aba / voltou depois do prazo):
        // encerra a tentativa ao reabrir, em vez de deixá-la seguir além do tempo.
        if (durationMin > 0 && effectiveRemaining(attempt) <= 0) {
            finalizeAttempt(attempt, user);
            return new AttemptResumeResponse(attemptId, attempt.getExamTitle(),
                attempt.getTotalQuestions(), durationMin, 0, "FINISHED");
        }

        int effective = effectiveRemaining(attempt);
        attempt.setTimeRemainingSeconds(effective);
        attempt.setTimerUpdatedAt(Instant.now());
        attempt.setTimerRunning(true);
        examAttemptRepository.save(attempt);

        return new AttemptResumeResponse(attemptId, attempt.getExamTitle(),
            attempt.getTotalQuestions(), durationMin, effective, attempt.getStatus());
    }

    /** True quando a tentativa tem prazo (duração &gt; 0) e o tempo já se esgotou. */
    private boolean timeIsUp(ExamAttempt attempt) {
        if (attempt.getExamId() == null) return false;
        int durationMin = examRepository.findById(attempt.getExamId())
            .map(e -> e.getDuration() != null ? e.getDuration() : 0).orElse(0);
        return durationMin > 0 && effectiveRemaining(attempt) <= 0;
    }

    /** Tempo restante real = snapshot − decorrido desde a âncora (se o relógio está rodando). */
    private int effectiveRemaining(ExamAttempt attempt) {
        Integer stored = attempt.getTimeRemainingSeconds();
        if (stored == null) {
            int durationMin = attempt.getExamId() == null ? 0
                : examRepository.findById(attempt.getExamId())
                    .map(e -> e.getDuration() != null ? e.getDuration() : 0).orElse(0);
            stored = durationMin * 60;
        }
        if (Boolean.TRUE.equals(attempt.getTimerRunning()) && attempt.getTimerUpdatedAt() != null) {
            long elapsed = Duration.between(attempt.getTimerUpdatedAt(), Instant.now()).getSeconds();
            return (int) Math.max(0, stored - elapsed);
        }
        return Math.max(0, stored);
    }

    @Transactional(readOnly = true)
    public List<AttemptAnswerDetailResponse> getAttemptAnswers(String attemptId, String userEmail) {
        User user = findUser(userEmail);
        ExamAttempt attempt = findAttemptOwned(attemptId, user.getId());

        List<Question> questions = orderedQuestionsForAttempt(attempt);
        Map<UUID, Integer> questionNumberMap = IntStream.range(0, questions.size())
            .boxed()
            .collect(Collectors.toMap(i -> questions.get(i).getQuestionId(), i -> i + 1));

        return attemptAnswerRepository.findByAttemptId(attempt.getId()).stream()
            .filter(a -> questionNumberMap.containsKey(a.getQuestionId()))
            .map(a -> {
                String correctOptionId = questionOptionRepository
                    .findCorrectByQuestionId(a.getQuestionId())
                    .stream().findFirst()
                    .map(o -> o.getAnswerId().toString())
                    .orElse(null);
                // Conjunto marcado: usa o CSV (múltipla) ou cai no id único (compat / dados antigos).
                List<String> selectedIds = (a.getSelectedOptionIds() != null && !a.getSelectedOptionIds().isBlank())
                    ? Arrays.stream(a.getSelectedOptionIds().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList()
                    : List.of(a.getSelectedOptionId().toString());
                return new AttemptAnswerDetailResponse(
                    questionNumberMap.get(a.getQuestionId()),
                    a.getSelectedOptionId().toString(),
                    selectedIds,
                    a.isCorrect(),
                    correctOptionId
                );
            })
            .toList();
    }

    private FinishAttemptResponse.ScoreDto buildScoreDto(ExamAttempt attempt, int correct, int total) {
        String examType = examRepository.findById(attempt.getExamId())
            .map(Exam::getExamType)
            .orElse(null);

        int easyCorrect = 0, easyTotal = 0;
        int mediumCorrect = 0, mediumTotal = 0;
        int hardCorrect = 0, hardTotal = 0;

        for (Object[] row : attemptAnswerRepository.findDifficultyStatsByAttemptId(attempt.getId())) {
            String diff = ((String) row[0]).toUpperCase();
            int rowTotal = ((Number) row[1]).intValue();
            int rowCorrect = ((Number) row[2]).intValue();
            switch (diff) {
                case "EASY" -> { easyTotal = rowTotal; easyCorrect = rowCorrect; }
                case "HARD" -> { hardTotal = rowTotal; hardCorrect = rowCorrect; }
                default     -> { mediumTotal = rowTotal; mediumCorrect = rowCorrect; }
            }
        }

        ScoreInput input = new ScoreInput(correct, total,
            easyCorrect, easyTotal, mediumCorrect, mediumTotal, hardCorrect, hardTotal);
        ScoreResult result = scoreStrategyFactory.select(examType, input).calculate(input);

        FinishAttemptResponse.DifficultyBreakdown breakdown = result.difficultyBreakdown() != null
            ? new FinishAttemptResponse.DifficultyBreakdown(
                result.difficultyBreakdown().easyCorrect(), result.difficultyBreakdown().easyTotal(),
                result.difficultyBreakdown().mediumCorrect(), result.difficultyBreakdown().mediumTotal(),
                result.difficultyBreakdown().hardCorrect(), result.difficultyBreakdown().hardTotal())
            : null;

        return new FinishAttemptResponse.ScoreDto(
            result.strategy(), result.percentage(), result.correctAnswers(), result.totalQuestions(),
            result.officialScore(), result.estimatedScoreMin(), result.estimatedScoreMax(),
            result.coherence(), breakdown);
    }

    /**
     * XP por acerto: F=2, M=3, D=5; bônus de 20 XP ao concluir. Rebalanceado em 2026-10-12
     * (antes F=5/M=8/D=12 + 25) — um ENEM de 90 questões com 60% rende ~180 XP em vez de ~455.
     */
    private int calculateExamXp(UUID attemptId) {
        List<AttemptAnswer> answers = attemptAnswerRepository.findByAttemptId(attemptId);
        int xp = 20; // bônus de conclusão
        for (AttemptAnswer a : answers) {
            if (!a.isCorrect()) continue;
            UUID questionId = a.getQuestionId();
            String diff = questionRepository.findById(questionId)
                .map(q -> q.getDifficulty() != null ? q.getDifficulty().toUpperCase() : "MEDIUM")
                .orElse("MEDIUM");
            xp += switch (diff) {
                case "EASY"  -> 2;
                case "HARD"  -> 5;
                default      -> 3;
            };
        }
        return xp;
    }

    private static boolean isAdmin(User user) {
        return user.getRoles() != null && user.getRoles().stream()
            .map(com.platform.shared.entity.Role::getName)
            .anyMatch(n -> "ADMIN".equals(n) || "ROLE_ADMIN".equals(n));
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário"));
    }

    private ExamAttempt findAttemptOwned(String attemptId, UUID userId) {
        ExamAttempt attempt = examAttemptRepository.findById(UUID.fromString(attemptId))
            .orElseThrow(() -> BusinessException.notFound("Tentativa"));
        if (!attempt.getUserId().equals(userId)) {
            throw BusinessException.forbidden();
        }
        return attempt;
    }
}
