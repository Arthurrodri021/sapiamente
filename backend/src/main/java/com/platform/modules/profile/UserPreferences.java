package com.platform.modules.profile;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_preferences")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserPreferences {

    public static final int DEFAULT_QUESTIONS_PER_EXAM = 45;
    public static final String DEFAULT_DIFFICULTY = "MEDIUM";
    public static final String DEFAULT_TIME_FORMAT = "MINUTES";
    public static final String DEFAULT_DIGEST_FREQUENCY = "WEEKLY";

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "notify_simulados", nullable = false)
    @Builder.Default
    private boolean notifySimulados = true;

    @Column(name = "notify_streak", nullable = false)
    @Builder.Default
    private boolean notifyStreak = true;

    @Column(name = "notify_achievements", nullable = false)
    @Builder.Default
    private boolean notifyAchievements = true;

    /** Push "Seus corações recarregaram" (só faz sentido para Free). */
    @Column(name = "notify_hearts", nullable = false)
    @Builder.Default
    private boolean notifyHearts = true;

    /** Push "O Desafio do Dia está esperando você". */
    @Column(name = "notify_daily_challenge", nullable = false)
    @Builder.Default
    private boolean notifyDailyChallenge = true;

    /** Push "prova chegando" (job futuro de lembrete de provas). */
    @Column(name = "notify_exams", nullable = false)
    @Builder.Default
    private boolean notifyExams = true;

    @Column(name = "dark_mode", nullable = false)
    @Builder.Default
    private boolean darkMode = false;

    @Column(name = "questions_per_exam", nullable = false)
    @Builder.Default
    private int questionsPerExam = DEFAULT_QUESTIONS_PER_EXAM;

    @Column(name = "default_difficulty", nullable = false, length = 10)
    @Builder.Default
    private String defaultDifficulty = DEFAULT_DIFFICULTY;

    /** Matérias de foco separadas por vírgula. Vazio = nenhuma. */
    @Column(name = "focus_subjects", nullable = false, length = 2000)
    @Builder.Default
    private String focusSubjects = "";

    /** Área preferida na roleta: LINGUAGENS | HUMANAS | EXATAS. Vazio = nenhuma. */
    @Column(name = "preferred_area", nullable = false, length = 20)
    @Builder.Default
    private String preferredArea = "";

    /** Tipo de prova preferido (ENEM, FUVEST...). Vazio = nenhum. */
    @Column(name = "preferred_exam_type", nullable = false, length = 50)
    @Builder.Default
    private String preferredExamType = "";

    /** Coleta de perfil pós-cadastro concluída. */
    @Column(name = "onboarding_completed", nullable = false)
    @Builder.Default
    private boolean onboardingCompleted = false;

    /** Tutorial guiado da roleta já exibido. */
    @Column(name = "roleta_tutorial_seen", nullable = false)
    @Builder.Default
    private boolean roletaTutorialSeen = false;

    /** Formato de exibição de duração no simulado: MINUTES | HOURS_MINUTES. */
    @Column(name = "time_format", nullable = false, length = 20)
    @Builder.Default
    private String timeFormat = DEFAULT_TIME_FORMAT;

    /**
     * Frequência do e-mail de evolução (resumo de tempo estudado e % de acerto): WEEKLY | MONTHLY.
     * O envio em si é controlado por {@link #notifySimulados} (reaproveitado como opt-out geral).
     */
    @Column(name = "digest_frequency", nullable = false, length = 20)
    @Builder.Default
    private String digestFrequency = DEFAULT_DIGEST_FREQUENCY;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
