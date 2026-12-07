package com.platform.modules.auth.dto;

public record RegisterResponse(
    String userId,
    String name,
    String email
) {}
