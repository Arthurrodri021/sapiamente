package com.platform.modules.examevents;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Quando o aluno viu/adiou o popup de datas de prova — por usuário, não por navegador. Ver V97. */
@Entity
@Table(name = "exam_popup_state")
@Getter @Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExamPopupState {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    /** Dia em que o aluno fechou o popup (ele aparece 1x por dia). */
    @Column(name = "last_seen_date")
    private LocalDate lastSeenDate;

    /** "Agora não" sem provas escolhidas: não pergunta de novo antes desta data. */
    @Column(name = "snooze_until")
    private LocalDate snoozeUntil;

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
