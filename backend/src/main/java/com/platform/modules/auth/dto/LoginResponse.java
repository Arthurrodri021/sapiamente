package com.platform.modules.auth.dto;

import java.util.List;

public record LoginResponse(
    String accessToken,
    String refreshToken,
    String tokenType,
    long expiresIn,
    UserSummary user
) {
    public record UserSummary(
        String id,
        String name,
        String email,
        List<String> roles,
        String plan
    ) {}
}
