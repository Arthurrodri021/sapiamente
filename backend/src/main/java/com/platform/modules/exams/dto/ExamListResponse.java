package com.platform.modules.exams.dto;

import java.util.List;

public record ExamListResponse(
    List<ExamSummaryDto> items,
    int page,
    int size,
    long totalItems,
    /** Seção (módulo) atual do usuário — para pré-selecionar o filtro "Tipo". "" = todas. */
    String userSectionId
) {
    public record ExamSummaryDto(
        String id,
        String title,
        String examType,
        Integer year,
        int totalQuestions,
        String difficulty,
        int durationMinutes,
        int coinCost,  // moedas para iniciar (0 = Premium/grátis)
        boolean hasLanguageSelection,  // prova exige escolher inglês/espanhol ao iniciar
        /** Seção de estudo da prova (VESTIBULAR, OAB, ...) derivada do examType; "" = não classificável. */
        String section
    ) {}
}
