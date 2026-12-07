package com.platform.modules.exams.dto;

import jakarta.validation.constraints.Min;

public record PauseAttemptRequest(
    @Min(0) int timeRemainingSeconds
) {}
