package com.platform.modules.ads.dto;

/**
 * Configuração pública dos anúncios (GET /api/ads/config), lida pelo web e pelo app.
 * As flags já vêm EFETIVAS (chave geral && plataforma && formato) — o cliente só aplica o gate
 * de plano (Premium nunca vê anúncio).
 */
public record AdsConfigResponse(
    boolean enabled,
    Web web,
    App app
) {
    public record Web(
        boolean enabled,
        boolean banner,
        boolean sidebar,
        boolean vignette,
        int trilhaVignetteEvery,
        int vignetteSkipSeconds
    ) {}

    public record App(
        boolean enabled,
        boolean banner,
        boolean rewarded,
        boolean interstitial,
        /** Intersticial ao abrir o simulado (efetivo: já considera o liga-desliga dos intersticiais). */
        boolean simuladoStartInterstitial,
        /** Intersticial ao concluir o simulado (efetivo). */
        boolean simuladoEndInterstitial,
        /** Trilha: intersticial premiado a cada N questões (0 = desligado por questões). */
        int trilhaInterstitialEvery,
        /** Trilha: intersticial premiado a cada N minutos (0 = desligado por tempo). */
        int trilhaInterstitialMinutes,
        int simuladoStartDailyLimit,
        /** Moedas do intersticial premiado da Trilha (o app mostra na tela de introdução). */
        int trilhaRewardCoins,
        /** Intersticial ao começar a Trilha (efetivo). */
        boolean trilhaStartInterstitial,
        /** Intersticial ao pausar/sair do simulado (efetivo). */
        boolean simuladoPauseInterstitial,
        /** Premiado ao usar um power-up na Trilha (efetivo). */
        boolean powerUpUseRewarded,
        /** Premiado para ganhar corações quando acabam (efetivo). */
        boolean heartsRewarded,
        /** Corações ganhos por vídeo. */
        int heartsRewardAmount,
        /** Minutos de espera entre um vídeo de corações e o próximo. */
        int heartsCooldownMinutes,
        /** IDs dos blocos do AdMob por ponto de exibição (editáveis no admin). */
        Units units,
        /** Trilha: primeiro anúncio da partida após N questões (0 = desligado por questões). */
        int trilhaFirstAdAfterQuestions,
        /** Trilha: primeiro anúncio da partida após N minutos (0 = desligado por tempo). */
        int trilhaFirstAdAfterMinutes,
        /** Revisar meus erros: intersticial a cada N questões revisadas (0 = desligado; efetivo). */
        int reviewInterstitialEvery
    ) {}

    /** IDs dos blocos do AdMob. Vazio = o app não pede anúncio naquele ponto. */
    public record Units(
        String bannerHome,
        String simuladoStartInterstitial,
        String simuladoResultInterstitial,
        String challengeInterstitial,
        String simuladoRewarded,
        String trilhaRewardedInterstitial,
        String powerUpRewarded,
        String trilhaStartInterstitial,
        String powerUpUseRewarded,
        String heartsRewarded,
        String reviewInterstitial
    ) {}
}
