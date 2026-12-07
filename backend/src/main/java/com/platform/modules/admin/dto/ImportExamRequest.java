package com.platform.modules.admin.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Schema real de importação de prova via JSON (ex.: enem_2025_d1_cd1_azul.json).
 *
 * <pre>
 * {
 *   "exam": {
 *     "examCode": "ENEM_2025", "name": "...", "year": 2025,
 *     "examType": "Regular", "examDay": 1, "durationMinutes": 330,
 *     "tags": ["ENEM", "Linguagens", ...]
 *   },
 *   "questions": [
 *     { "questionCode": "ENEM_2025_REG_D1_01_ING", "language": "en",
 *       "questionType": "single", "difficulty": "MEDIUM",
 *       "subject": "Linguagens, Códigos e suas Tecnologias", "optionText": "ingles",
 *       "tags": ["..."], "statement": "...|img|CODE.jpg|/img|...",
 *       "answers": [ { "label": "A", "text": "...", "correct": false }, ... ] }
 *   ]
 * }
 * </pre>
 *
 * Imagens são referenciadas dentro do {@code statement} como {@code |img|CODE.jpg|/img|};
 * não há armazenamento de imagem nesta etapa (o statement é persistido como veio).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ImportExamRequest(
    Exam exam,
    List<Question> questions
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Exam(
        String examCode,
        String name,
        Integer year,
        String examType,
        Integer examDay,
        Integer durationMinutes,
        List<String> tags,
        /** Prova com seleção de língua estrangeira (aluno escolhe inglês/espanhol). */
        Boolean hasLanguageSelection
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Question(
        String questionCode,
        /** CO_ITEM do INEP (preenchido pelo fluxo "JSON x TRI ENEM"); não sobrescreve o questionCode. */
        String coItem,
        String language,
        String questionType,
        String difficulty,
        String subject,
        String optionText,
        List<String> tags,
        String statement,
        List<Answer> answers
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Answer(
        String label,
        String text,
        Boolean correct,
        String comment
    ) {}
}
