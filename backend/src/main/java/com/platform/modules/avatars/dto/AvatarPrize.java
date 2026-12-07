package com.platform.modules.avatars.dto;

/** Ícone ganho numa recompensa (ex.: prêmio diário). {@code seasonLabel} null para não sazonal. */
public record AvatarPrize(String id, String label, String seasonLabel) {}
