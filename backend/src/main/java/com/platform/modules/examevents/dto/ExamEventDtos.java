package com.platform.modules.examevents.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

/** Contratos das datas de prova (aluno e admin). */
public final class ExamEventDtos {

    private ExamEventDtos() {}

    /** Uma prova para o aluno: dias até ela e se ele marcou que vai prestar. */
    public record StudentExamEvent(
        String id,
        String name,
        String examType,
        String date,
        String details,
        long daysUntil,
        boolean selected
    ) {}

    /**
     * {@code GET /api/exam-events}: provas futuras (ativas) e se o aluno já escolheu alguma.
     * {@code popup}: o que mostrar HOJE ao entrar no app, decidido no servidor por usuário —
     * {@code COUNTDOWN} (contagem das escolhidas), {@code CHOOSE} (pedir para escolher) ou
     * {@code null} (já viu hoje / adiou / não há provas).
     */
    public record StudentExamEventsResponse(List<StudentExamEvent> events, boolean hasSelection, String popup) {}

    /** {@code PUT /api/exam-events/mine}: ids das provas que o aluno vai prestar (substitui a lista). */
    public record SetMyExamEventsRequest(@NotNull @Size(max = 30) List<String> ids) {}

    /** Prova na tela do admin. */
    public record AdminExamEvent(
        String id, String name, String examType, String date, String details, boolean active, long students
    ) {}

    /** Criar/editar prova (admin). */
    public record AdminExamEventRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 40) String examType,
        @NotNull LocalDate date,
        @Size(max = 255) String details,
        Boolean active
    ) {}
}
