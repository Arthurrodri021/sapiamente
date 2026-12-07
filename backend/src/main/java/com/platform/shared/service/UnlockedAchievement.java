package com.platform.shared.service;

/** Conquista recém-desbloqueada num evento (para a celebração animada no front). */
public record UnlockedAchievement(String code, String name, int xpReward, String icon) {}
