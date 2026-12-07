package com.platform.modules.auth.dto;

import com.platform.shared.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;

public record ResetPasswordRequest(
    @NotBlank String token,
    @NotBlank @StrongPassword String newPassword
) {}
