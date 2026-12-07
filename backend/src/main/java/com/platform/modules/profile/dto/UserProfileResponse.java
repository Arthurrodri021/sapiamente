package com.platform.modules.profile.dto;

import java.util.List;

public record UserProfileResponse(
    String id,
    String name,
    String email,
    List<String> roles,
    String plan,
    int level,
    int xp,
    int streakDays,
    boolean emailVerified,
    int coins,
    int lives,
    int livesMax,
    int xpToNextLevel,
    int levelThreshold,
    boolean hasAvatar,
    /** Se o usuário já aceitou a versão vigente dos Termos de Uso. */
    boolean termsAccepted
) {}
