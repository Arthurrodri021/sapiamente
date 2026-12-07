package com.platform.modules.profile.dto;

import jakarta.validation.constraints.NotBlank;

public record EmailChangeConfirmRequest(@NotBlank String token) {}
