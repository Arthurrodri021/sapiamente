package com.platform.modules.profile;

import com.platform.modules.profile.dto.OnboardingRequest;
import com.platform.modules.sections.StudySection;
import com.platform.modules.profile.dto.UserPreferencesRequest;
import com.platform.modules.profile.dto.UserPreferencesResponse;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserPreferencesService {

    public static final int MIN_QUESTIONS_PER_EXAM = 5;
    public static final int MAX_QUESTIONS_PER_EXAM = 180;
    public static final int MAX_FOCUS_SUBJECTS = 20;
    public static final int MAX_FOCUS_SUBJECT_LENGTH = 60;

    private static final Set<String> ALLOWED_DIFFICULTIES = Set.of("EASY", "MEDIUM", "HARD");
    private static final Set<String> ALLOWED_AREAS = Set.of("LINGUAGENS", "HUMANAS", "EXATAS");
    private static final Set<String> ALLOWED_TIME_FORMATS = Set.of("MINUTES", "HOURS_MINUTES");
    private static final Set<String> ALLOWED_DIGEST_FREQUENCIES = Set.of("WEEKLY", "MONTHLY");

    private final UserRepository userRepository;
    private final UserPreferencesRepository userPreferencesRepository;

    @Transactional(readOnly = true)
    public UserPreferencesResponse getPreferences(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        return userPreferencesRepository.findById(user.getId())
            .map(this::toResponse)
            .orElseGet(this::defaults);
    }

    @Transactional
    public UserPreferencesResponse updatePreferences(String email, UserPreferencesRequest request) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        List<String> focusSubjects = validate(request);
        String timeFormat = request.timeFormat() == null || request.timeFormat().isBlank()
            ? UserPreferences.DEFAULT_TIME_FORMAT
            : request.timeFormat().trim().toUpperCase();
        if (!ALLOWED_TIME_FORMATS.contains(timeFormat)) {
            throw BusinessException.badRequest("timeFormat deve ser MINUTES ou HOURS_MINUTES");
        }
        String digestFrequency = request.digestFrequency() == null || request.digestFrequency().isBlank()
            ? UserPreferences.DEFAULT_DIGEST_FREQUENCY
            : request.digestFrequency().trim().toUpperCase();
        if (!ALLOWED_DIGEST_FREQUENCIES.contains(digestFrequency)) {
            throw BusinessException.badRequest("digestFrequency deve ser WEEKLY ou MONTHLY");
        }

        UserPreferences prefs = userPreferencesRepository.findById(user.getId())
            .orElseGet(() -> UserPreferences.builder().userId(user.getId()).build());

        prefs.setNotifySimulados(request.notifySimulados());
        prefs.setNotifyStreak(request.notifyStreak());
        prefs.setNotifyAchievements(request.notifyAchievements());
        prefs.setDarkMode(request.darkMode());
        prefs.setQuestionsPerExam(request.questionsPerExam());
        prefs.setDefaultDifficulty(request.defaultDifficulty());
        prefs.setFocusSubjects(String.join(",", focusSubjects));
        prefs.setTimeFormat(timeFormat);
        prefs.setDigestFrequency(digestFrequency);
        if (request.notifyHearts() != null) prefs.setNotifyHearts(request.notifyHearts());
        if (request.notifyDailyChallenge() != null) prefs.setNotifyDailyChallenge(request.notifyDailyChallenge());
        if (request.notifyExams() != null) prefs.setNotifyExams(request.notifyExams());

        UserPreferences saved = userPreferencesRepository.save(prefs);
        log.info("event=preferences_updated user_id={}", user.getId());

        return toResponse(saved);
    }

    /** Coleta de perfil pós-cadastro: salva área/tipo de prova preferidos e marca o onboarding feito. */
    @Transactional
    public UserPreferencesResponse saveOnboarding(String email, OnboardingRequest request) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        String area = request.preferredArea() == null ? "" : request.preferredArea().trim().toUpperCase();
        if (!area.isEmpty() && !ALLOWED_AREAS.contains(area)) {
            throw BusinessException.badRequest("preferredArea deve ser LINGUAGENS, HUMANAS ou EXATAS");
        }
        // Seção de estudo (PD-3): guardada em preferred_exam_type. Aceita id de seção ou família
        // (FUVEST → VESTIBULAR); grava o id canônico da seção. Vazio = pulou o onboarding.
        String rawSection = request.preferredExamType() == null ? "" : request.preferredExamType().trim();
        String examType = "";
        if (!rawSection.isEmpty()) {
            StudySection section = StudySection.resolve(rawSection);
            if (section == null) {
                throw BusinessException.badRequest(
                    "preferredExamType (seção) inválido: use ENEM, VESTIBULAR, CONCURSO, OAB ou RESIDENCIA");
            }
            examType = section.id();
        }

        UserPreferences prefs = userPreferencesRepository.findById(user.getId())
            .orElseGet(() -> UserPreferences.builder().userId(user.getId()).build());
        prefs.setPreferredArea(area);
        prefs.setPreferredExamType(examType);
        prefs.setOnboardingCompleted(true);

        UserPreferences saved = userPreferencesRepository.save(prefs);
        log.info("event=onboarding_completed user_id={} area={} exam_type={}", user.getId(), area, examType);
        return toResponse(saved);
    }

    /**
     * Troca a seção de estudo (módulo) do usuário — usado pelo seletor na Trilha de progresso.
     * Isola a trilha "main" para a seção escolhida. Aceita id de seção ou família (FUVEST →
     * VESTIBULAR); grava o id canônico. Vazio limpa a seção (volta a mostrar tudo).
     */
    @Transactional
    public UserPreferencesResponse setSection(String email, String section) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        String raw = section == null ? "" : section.trim();
        String examType = "";
        if (!raw.isEmpty()) {
            StudySection resolved = StudySection.resolve(raw);
            if (resolved == null) {
                throw BusinessException.badRequest(
                    "Seção inválida: use VESTIBULAR, CONCURSO, OAB ou RESIDENCIA");
            }
            examType = resolved.id();
        }

        UserPreferences prefs = userPreferencesRepository.findById(user.getId())
            .orElseGet(() -> UserPreferences.builder().userId(user.getId()).build());
        prefs.setPreferredExamType(examType);

        UserPreferences saved = userPreferencesRepository.save(prefs);
        log.info("event=section_changed user_id={} section={}", user.getId(), examType);
        return toResponse(saved);
    }

    /** Marca o tutorial guiado da roleta como já exibido (não repete nas próximas visitas). */
    @Transactional
    public UserPreferencesResponse markRoletaTutorialSeen(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> BusinessException.notFound("Usuário não encontrado"));

        UserPreferences prefs = userPreferencesRepository.findById(user.getId())
            .orElseGet(() -> UserPreferences.builder().userId(user.getId()).build());
        prefs.setRoletaTutorialSeen(true);

        return toResponse(userPreferencesRepository.save(prefs));
    }

    /** Valida o request e retorna a lista de focusSubjects normalizada (trim, sem vazios). */
    private List<String> validate(UserPreferencesRequest request) {
        if (request.questionsPerExam() < MIN_QUESTIONS_PER_EXAM || request.questionsPerExam() > MAX_QUESTIONS_PER_EXAM) {
            throw BusinessException.badRequest(
                "questionsPerExam deve estar entre " + MIN_QUESTIONS_PER_EXAM + " e " + MAX_QUESTIONS_PER_EXAM);
        }
        if (request.defaultDifficulty() == null || !ALLOWED_DIFFICULTIES.contains(request.defaultDifficulty())) {
            throw BusinessException.badRequest("defaultDifficulty deve ser EASY, MEDIUM ou HARD");
        }

        List<String> subjects = request.focusSubjects() == null ? List.of() : request.focusSubjects();
        if (subjects.size() > MAX_FOCUS_SUBJECTS) {
            throw BusinessException.badRequest("focusSubjects deve ter no máximo " + MAX_FOCUS_SUBJECTS + " itens");
        }

        List<String> normalized = subjects.stream()
            .filter(s -> s != null && !s.isBlank())
            .map(String::trim)
            .toList();

        for (String subject : normalized) {
            if (subject.length() > MAX_FOCUS_SUBJECT_LENGTH) {
                throw BusinessException.badRequest(
                    "Cada item de focusSubjects deve ter no máximo " + MAX_FOCUS_SUBJECT_LENGTH + " caracteres");
            }
            if (subject.contains(",")) {
                throw BusinessException.badRequest("Itens de focusSubjects não podem conter vírgula");
            }
        }
        return normalized;
    }

    private UserPreferencesResponse defaults() {
        return new UserPreferencesResponse(
            true, true, true, false,
            UserPreferences.DEFAULT_QUESTIONS_PER_EXAM,
            UserPreferences.DEFAULT_DIFFICULTY,
            List.of(),
            "", "", false, false,
            UserPreferences.DEFAULT_TIME_FORMAT,
            UserPreferences.DEFAULT_DIGEST_FREQUENCY,
            true, true, true
        );
    }

    private UserPreferencesResponse toResponse(UserPreferences prefs) {
        return new UserPreferencesResponse(
            prefs.isNotifySimulados(),
            prefs.isNotifyStreak(),
            prefs.isNotifyAchievements(),
            prefs.isDarkMode(),
            prefs.getQuestionsPerExam(),
            prefs.getDefaultDifficulty(),
            parseFocusSubjects(prefs.getFocusSubjects()),
            prefs.getPreferredArea(),
            prefs.getPreferredExamType(),
            prefs.isOnboardingCompleted(),
            prefs.isRoletaTutorialSeen(),
            prefs.getTimeFormat(),
            prefs.getDigestFrequency(),
            prefs.isNotifyHearts(),
            prefs.isNotifyDailyChallenge(),
            prefs.isNotifyExams()
        );
    }

    private List<String> parseFocusSubjects(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        return Arrays.stream(raw.split(","))
            .map(String::trim)
            .filter(s -> !s.isBlank())
            .collect(Collectors.toUnmodifiableList());
    }
}
