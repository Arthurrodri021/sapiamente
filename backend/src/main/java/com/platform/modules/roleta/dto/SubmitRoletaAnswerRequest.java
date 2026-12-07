package com.platform.modules.roleta.dto;

public record SubmitRoletaAnswerRequest(
    String questionId,
    String selectedOptionId
) {}
