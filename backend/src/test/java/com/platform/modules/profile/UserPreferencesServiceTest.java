package com.platform.modules.profile;

import com.platform.modules.profile.dto.OnboardingRequest;
import com.platform.modules.profile.dto.UserPreferencesRequest;
import com.platform.modules.profile.dto.UserPreferencesResponse;
import com.platform.shared.entity.User;
import com.platform.shared.exception.BusinessException;
import com.platform.shared.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserPreferencesServiceTest {

    @Mock UserRepository userRepository;
    @Mock UserPreferencesRepository userPreferencesRepository;
    @InjectMocks UserPreferencesService userPreferencesService;

    private final UUID userId = UUID.randomUUID();
    private User user;

    @BeforeEach
    void setUp() {
        user = User.builder().id(userId).name("Ana").email("ana@x.com").build();
        lenient().when(userRepository.findByEmail("ana@x.com")).thenReturn(Optional.of(user));
        lenient().when(userPreferencesRepository.save(any(UserPreferences.class)))
            .thenAnswer(inv -> inv.getArgument(0));
    }

    private UserPreferencesRequest validRequest() {
        return new UserPreferencesRequest(false, true, false, true, 90, "HARD",
            List.of("Matemática", "Física"), "HOURS_MINUTES", "MONTHLY", false, true, false);
    }

    // ---------- getPreferences ----------

    @Test
    void getPreferences_withoutRow_returnsDefaultsWithoutCreating() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        UserPreferencesResponse response = userPreferencesService.getPreferences("ana@x.com");

        assertThat(response.notifySimulados()).isTrue();
        assertThat(response.notifyStreak()).isTrue();
        assertThat(response.notifyAchievements()).isTrue();
        assertThat(response.darkMode()).isFalse();
        assertThat(response.questionsPerExam()).isEqualTo(45);
        assertThat(response.defaultDifficulty()).isEqualTo("MEDIUM");
        assertThat(response.focusSubjects()).isEmpty();
        assertThat(response.timeFormat()).isEqualTo("MINUTES");
        assertThat(response.digestFrequency()).isEqualTo("WEEKLY");
        assertThat(response.notifyHearts()).isTrue();
        assertThat(response.notifyDailyChallenge()).isTrue();
        assertThat(response.notifyExams()).isTrue();
        verify(userPreferencesRepository, never()).save(any());
    }

    @Test
    void getPreferences_existingRow_parsesFocusSubjectsFromCommaSeparatedText() {
        UserPreferences prefs = UserPreferences.builder()
            .userId(userId).darkMode(true).questionsPerExam(30).defaultDifficulty("EASY")
            .focusSubjects("Matemática, Física ,Química")
            .build();
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(prefs));

        UserPreferencesResponse response = userPreferencesService.getPreferences("ana@x.com");

        assertThat(response.darkMode()).isTrue();
        assertThat(response.questionsPerExam()).isEqualTo(30);
        assertThat(response.defaultDifficulty()).isEqualTo("EASY");
        assertThat(response.focusSubjects()).containsExactly("Matemática", "Física", "Química");
    }

    @Test
    void getPreferences_unknownUser_isNotFound() {
        when(userRepository.findByEmail("ghost@x.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userPreferencesService.getPreferences("ghost@x.com"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ---------- updatePreferences ----------

    @Test
    void updatePreferences_withoutRow_insertsAndReturnsSavedState() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        UserPreferencesResponse response =
            userPreferencesService.updatePreferences("ana@x.com", validRequest());

        ArgumentCaptor<UserPreferences> captor = ArgumentCaptor.forClass(UserPreferences.class);
        verify(userPreferencesRepository).save(captor.capture());
        UserPreferences saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(userId);
        assertThat(saved.isNotifySimulados()).isFalse();
        assertThat(saved.isDarkMode()).isTrue();
        assertThat(saved.getQuestionsPerExam()).isEqualTo(90);
        assertThat(saved.getDefaultDifficulty()).isEqualTo("HARD");
        assertThat(saved.getFocusSubjects()).isEqualTo("Matemática,Física");
        assertThat(saved.getTimeFormat()).isEqualTo("HOURS_MINUTES");
        assertThat(saved.getDigestFrequency()).isEqualTo("MONTHLY");
        assertThat(saved.isNotifyHearts()).isFalse();
        assertThat(saved.isNotifyDailyChallenge()).isTrue();
        assertThat(saved.isNotifyExams()).isFalse();

        assertThat(response.notifyHearts()).isFalse();
        assertThat(response.notifyExams()).isFalse();
        assertThat(response.focusSubjects()).containsExactly("Matemática", "Física");
        assertThat(response.questionsPerExam()).isEqualTo(90);
        assertThat(response.timeFormat()).isEqualTo("HOURS_MINUTES");
        assertThat(response.digestFrequency()).isEqualTo("MONTHLY");
    }

    @Test
    void updatePreferences_nullPushPrefs_keepStoredValues() {
        // Clientes antigos (app mobile) não mandam os campos novos: null não pode desligar nada.
        UserPreferences existing = UserPreferences.builder()
            .userId(userId).notifyHearts(false).notifyDailyChallenge(true).notifyExams(false)
            .build();
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(existing));

        userPreferencesService.updatePreferences("ana@x.com",
            new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", List.of(), "MINUTES", "WEEKLY",
                null, null, null));

        assertThat(existing.isNotifyHearts()).isFalse();
        assertThat(existing.isNotifyDailyChallenge()).isTrue();
        assertThat(existing.isNotifyExams()).isFalse();
    }

    @Test
    void updatePreferences_existingRow_isUpdatedInPlace() {
        UserPreferences existing = UserPreferences.builder()
            .userId(userId).questionsPerExam(45).defaultDifficulty("MEDIUM").focusSubjects("")
            .build();
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(existing));

        userPreferencesService.updatePreferences("ana@x.com", validRequest());

        verify(userPreferencesRepository).save(existing);
        assertThat(existing.getQuestionsPerExam()).isEqualTo(90);
        assertThat(existing.getFocusSubjects()).isEqualTo("Matemática,Física");
    }

    @Test
    void updatePreferences_nullOrBlankFocusSubjects_savesEmptyString() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        UserPreferencesResponse response = userPreferencesService.updatePreferences("ana@x.com",
            new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", null, null, null, null, null, null));

        ArgumentCaptor<UserPreferences> captor = ArgumentCaptor.forClass(UserPreferences.class);
        verify(userPreferencesRepository).save(captor.capture());
        assertThat(captor.getValue().getFocusSubjects()).isEmpty();
        assertThat(response.focusSubjects()).isEmpty();
    }

    @Test
    void updatePreferences_nullTimeFormat_defaultsToMinutes() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        UserPreferencesResponse response = userPreferencesService.updatePreferences("ana@x.com",
            new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", List.of(), null, null, null, null, null));

        assertThat(response.timeFormat()).isEqualTo("MINUTES");
        assertThat(response.digestFrequency()).isEqualTo("WEEKLY");
    }

    @Test
    void updatePreferences_invalidTimeFormat_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.updatePreferences("ana@x.com",
                new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", List.of(), "SECONDS", "WEEKLY", null, null, null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("timeFormat")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userPreferencesRepository, never()).save(any());
    }

    @Test
    void updatePreferences_nullDigestFrequency_defaultsToWeekly() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        UserPreferencesResponse response = userPreferencesService.updatePreferences("ana@x.com",
            new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", List.of(), "MINUTES", null, null, null, null));

        assertThat(response.digestFrequency()).isEqualTo("WEEKLY");
    }

    @Test
    void updatePreferences_invalidDigestFrequency_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.updatePreferences("ana@x.com",
                new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", List.of(), "MINUTES", "DAILY", null, null, null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("digestFrequency")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userPreferencesRepository, never()).save(any());
    }

    // ---------- validações ----------

    @Test
    void updatePreferences_invalidDifficulty_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.updatePreferences("ana@x.com",
                new UserPreferencesRequest(true, true, true, false, 45, "IMPOSSIBLE", List.of(), "MINUTES", "WEEKLY", null, null, null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("defaultDifficulty")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userPreferencesRepository, never()).save(any());
    }

    @Test
    void updatePreferences_questionsPerExamBelowRange_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.updatePreferences("ana@x.com",
                new UserPreferencesRequest(true, true, true, false, 4, "MEDIUM", List.of(), "MINUTES", "WEEKLY", null, null, null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("questionsPerExam")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userPreferencesRepository, never()).save(any());
    }

    @Test
    void updatePreferences_questionsPerExamAboveRange_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.updatePreferences("ana@x.com",
                new UserPreferencesRequest(true, true, true, false, 181, "MEDIUM", List.of(), "MINUTES", "WEEKLY", null, null, null)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void updatePreferences_moreThan20FocusSubjects_isBadRequest() {
        List<String> tooMany = IntStream.rangeClosed(1, 21).mapToObj(i -> "Materia" + i).toList();

        assertThatThrownBy(() -> userPreferencesService.updatePreferences("ana@x.com",
                new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", tooMany, "MINUTES", "WEEKLY", null, null, null)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void updatePreferences_focusSubjectTooLong_isBadRequest() {
        String longSubject = "a".repeat(61);

        assertThatThrownBy(() -> userPreferencesService.updatePreferences("ana@x.com",
                new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", List.of(longSubject), "MINUTES", "WEEKLY", null, null, null)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void updatePreferences_focusSubjectWithComma_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.updatePreferences("ana@x.com",
                new UserPreferencesRequest(true, true, true, false, 45, "MEDIUM", List.of("Mat,Fis"), "MINUTES", "WEEKLY", null, null, null)))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("vírgula")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userPreferencesRepository, never()).save(any());
    }

    // ---------- onboarding ----------

    @Test
    void saveOnboarding_salvaAreaEExamType_normalizaEMarcaCompleto() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        UserPreferencesResponse response = userPreferencesService.saveOnboarding("ana@x.com",
            new OnboardingRequest("exatas", "ENEM"));

        ArgumentCaptor<UserPreferences> captor = ArgumentCaptor.forClass(UserPreferences.class);
        verify(userPreferencesRepository).save(captor.capture());
        UserPreferences saved = captor.getValue();
        assertThat(saved.getPreferredArea()).isEqualTo("EXATAS");
        // ENEM é família de Vestibular → grava o id canônico da seção (VESTIBULAR).
        assertThat(saved.getPreferredExamType()).isEqualTo("VESTIBULAR");
        assertThat(saved.isOnboardingCompleted()).isTrue();

        assertThat(response.preferredArea()).isEqualTo("EXATAS");
        assertThat(response.onboardingCompleted()).isTrue();
    }

    @Test
    void saveOnboarding_areaVazia_ehPermitida() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        UserPreferencesResponse response = userPreferencesService.saveOnboarding("ana@x.com",
            new OnboardingRequest("", ""));

        assertThat(response.preferredArea()).isEmpty();
        assertThat(response.onboardingCompleted()).isTrue();
    }

    @Test
    void saveOnboarding_secaoPorFamilia_gravaIdCanonicoDaSecao() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());

        userPreferencesService.saveOnboarding("ana@x.com", new OnboardingRequest("EXATAS", "FUVEST"));

        ArgumentCaptor<UserPreferences> captor = ArgumentCaptor.forClass(UserPreferences.class);
        verify(userPreferencesRepository).save(captor.capture());
        // FUVEST é família da seção VESTIBULAR → grava o id canônico da seção.
        assertThat(captor.getValue().getPreferredExamType()).isEqualTo("VESTIBULAR");
    }

    @Test
    void saveOnboarding_secaoInvalida_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.saveOnboarding("ana@x.com",
                new OnboardingRequest("EXATAS", "prova-que-nao-existe")))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("seção")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userPreferencesRepository, never()).save(any());
    }

    @Test
    void saveOnboarding_areaInvalida_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.saveOnboarding("ana@x.com",
                new OnboardingRequest("BIOLOGIA", "ENEM")))
            .isInstanceOf(BusinessException.class)
            .hasMessageContaining("preferredArea")
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        verify(userPreferencesRepository, never()).save(any());
    }

    @Test
    void setSection_gravaIdCanonico_resolvePorFamilia_eLimpaComVazio() {
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.empty());
        when(userPreferencesRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        // Família FUVEST → id canônico VESTIBULAR.
        userPreferencesService.setSection("ana@x.com", "FUVEST");
        ArgumentCaptor<UserPreferences> c1 = ArgumentCaptor.forClass(UserPreferences.class);
        verify(userPreferencesRepository).save(c1.capture());
        assertThat(c1.getValue().getPreferredExamType()).isEqualTo("VESTIBULAR");

        // Vazio limpa a seção (volta a mostrar tudo).
        userPreferencesService.setSection("ana@x.com", "");
        ArgumentCaptor<UserPreferences> c2 = ArgumentCaptor.forClass(UserPreferences.class);
        verify(userPreferencesRepository, org.mockito.Mockito.times(2)).save(c2.capture());
        assertThat(c2.getValue().getPreferredExamType()).isEmpty();
    }

    @Test
    void setSection_secaoInvalida_isBadRequest() {
        assertThatThrownBy(() -> userPreferencesService.setSection("ana@x.com", "nao-existe"))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);
        verify(userPreferencesRepository, never()).save(any());
    }

    @Test
    void markRoletaTutorialSeen_ligaAFlag() {
        UserPreferences existing = UserPreferences.builder().userId(userId).build();
        when(userPreferencesRepository.findById(userId)).thenReturn(Optional.of(existing));

        UserPreferencesResponse response = userPreferencesService.markRoletaTutorialSeen("ana@x.com");

        verify(userPreferencesRepository).save(existing);
        assertThat(existing.isRoletaTutorialSeen()).isTrue();
        assertThat(response.roletaTutorialSeen()).isTrue();
    }
}
