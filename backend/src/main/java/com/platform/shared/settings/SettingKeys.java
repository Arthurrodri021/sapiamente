package com.platform.shared.settings;

/**
 * Chaves dos parâmetros em {@code app_settings}. Centraliza os nomes para evitar
 * strings mágicas espalhadas. Os defaults vivem nos seeds da migration V29 e nos
 * fallbacks dos getters do {@link SettingsService}.
 */
public final class SettingKeys {

    public static final String TIMEZONE = "gamification.timezone";
    public static final String CHALLENGE_RESET_INTERVAL_HOURS = "gamification.challenge.reset_interval_hours";
    public static final String RANKING_TIEBREAKER = "gamification.ranking.tiebreaker";
    public static final String RANKING_PAGE_SIZE = "gamification.ranking.page_size";
    public static final String SIMULADO_FREE_COST_COINS = "gamification.simulado.free_cost_coins";
    public static final String ROLETA_FILTERS_PREMIUM_ONLY = "gamification.roleta.filters_premium_only";
    /** XP (o mesmo da trilha de progresso) exigido por posição para desbloquear cada trilha. */
    public static final String ROLETA_UNLOCK_XP_PER_TRILHA = "gamification.roleta.unlock_xp_per_trilha";
    public static final String HEARTS_MAX = "gamification.hearts.max";
    public static final String HEARTS_RESET_INTERVAL_MINUTES = "gamification.hearts.reset_interval_minutes";
    public static final String HEARTS_BUY_SINGLE_COST = "gamification.hearts.buy_single_cost";
    public static final String HEARTS_BUY_PACK_COST = "gamification.hearts.buy_pack_cost";
    public static final String HEARTS_BUY_PACK_SIZE = "gamification.hearts.buy_pack_size";
    public static final String COINS_DAILY_LOGIN = "gamification.coins.daily_login";
    // Recompensas / presentes (PD-4) — knobs; a curva diária 1–7 fica no RewardService.
    public static final String REWARDS_DAILY_BASE_COINS = "gamification.rewards.daily_base_coins";
    public static final String REWARDS_WEEKLY_GIFT_COINS = "gamification.rewards.weekly_gift_coins";
    public static final String REWARDS_WEEKLY_VOUCHER_COUNT = "gamification.rewards.weekly_voucher_count";
    public static final String REWARDS_MONTHLY_BONUS_COINS = "gamification.rewards.monthly_bonus_coins";
    public static final String REWARDS_MONTHLY_VOUCHER_COUNT = "gamification.rewards.monthly_voucher_count";
    public static final String COINS_ROLETA_PER_CORRECT = "gamification.coins.roleta_per_correct";
    /** Custo em corações para iniciar uma Maratona (Free); Premium não paga. */
    public static final String MARATHON_START_HEARTS_COST = "gamification.marathon.start_hearts_cost";
    // Ligas semanais: quantos sobem/descem por sala e o tamanho da sala (coorte).
    public static final String LEAGUE_PROMOTE_COUNT = "gamification.league.promote_count";
    public static final String LEAGUE_RELEGATE_COUNT = "gamification.league.relegate_count";
    public static final String LEAGUE_COHORT_SIZE = "gamification.league.cohort_size";
    public static final String FEATURE_COIN_STORE_ENABLED = "feature.coin_store_enabled";

    // App mobile (Android) — controle de versão / force update (seed V72).
    public static final String MOBILE_ANDROID_MIN_VERSION = "mobile.android.min_version";
    public static final String MOBILE_ANDROID_LATEST_VERSION = "mobile.android.latest_version";
    public static final String MOBILE_ANDROID_UPDATE_URL = "mobile.android.update_url";
    public static final String MOBILE_ANDROID_UPDATE_MESSAGE = "mobile.android.update_message";

    // Anúncios (seed V82) — liga-desliga e frequências, expostos em GET /api/ads/config.
    public static final String ADS_ENABLED = "ads.enabled";
    public static final String ADS_WEB_ENABLED = "ads.web.enabled";
    public static final String ADS_WEB_BANNER_ENABLED = "ads.web.banner_enabled";
    public static final String ADS_WEB_SIDEBAR_ENABLED = "ads.web.sidebar_enabled";
    public static final String ADS_WEB_VIGNETTE_ENABLED = "ads.web.vignette_enabled";
    public static final String ADS_WEB_TRILHA_VIGNETTE_EVERY = "ads.web.trilha_vignette_every";
    public static final String ADS_WEB_VIGNETTE_SKIP_SECONDS = "ads.web.vignette_skip_seconds";
    public static final String ADS_APP_ENABLED = "ads.app.enabled";
    public static final String ADS_APP_BANNER_ENABLED = "ads.app.banner_enabled";
    public static final String ADS_APP_REWARDED_ENABLED = "ads.app.rewarded_enabled";
    public static final String ADS_APP_INTERSTITIAL_ENABLED = "ads.app.interstitial_enabled";
    public static final String ADS_APP_TRILHA_INTERSTITIAL_EVERY = "ads.app.trilha_interstitial_every";
    public static final String ADS_REWARD_SIMULADO_START_DAILY_LIMIT = "ads.reward.simulado_start_daily_limit";

    // AdMob (seed V84) — IDs dos blocos de anúncio do app, editáveis no admin.
    /** Prefixo das chaves de bloco: o valor é validado no formato ca-app-pub-…/… ao salvar. */
    public static final String ADS_APP_UNIT_PREFIX = "ads.app.unit.";
    public static final String ADS_APP_UNIT_BANNER_HOME = "ads.app.unit.banner_home";
    public static final String ADS_APP_UNIT_SIMULADO_RESULT_INTERSTITIAL = "ads.app.unit.simulado_result_interstitial";
    public static final String ADS_APP_UNIT_CHALLENGE_INTERSTITIAL = "ads.app.unit.challenge_interstitial";
    public static final String ADS_APP_UNIT_SIMULADO_REWARDED = "ads.app.unit.simulado_rewarded";
    public static final String ADS_APP_UNIT_TRILHA_REWARDED_INTERSTITIAL = "ads.app.unit.trilha_rewarded_interstitial";
    public static final String ADS_APP_UNIT_POWERUP_REWARDED = "ads.app.unit.powerup_rewarded";
    public static final String ADS_REWARD_TRILHA_COINS = "ads.reward.trilha_coins";
    public static final String ADS_REWARD_TRILHA_DAILY_LIMIT = "ads.reward.trilha_daily_limit";

    // Seed V85 — intersticial ao abrir/concluir o simulado e Trilha por tempo.
    public static final String ADS_APP_UNIT_SIMULADO_START_INTERSTITIAL = "ads.app.unit.simulado_start_interstitial";
    public static final String ADS_APP_SIMULADO_START_INTERSTITIAL_ENABLED = "ads.app.simulado_start_interstitial_enabled";
    public static final String ADS_APP_SIMULADO_END_INTERSTITIAL_ENABLED = "ads.app.simulado_end_interstitial_enabled";
    public static final String ADS_APP_TRILHA_INTERSTITIAL_MINUTES = "ads.app.trilha_interstitial_minutes";

    // Seed V87 — anúncio no começo da Trilha, ao pausar o simulado, ao usar power-up e
    // corações por vídeo (com intervalo entre um vídeo e outro).
    public static final String ADS_APP_UNIT_TRILHA_START_INTERSTITIAL = "ads.app.unit.trilha_start_interstitial";
    public static final String ADS_APP_UNIT_POWERUP_USE_REWARDED = "ads.app.unit.powerup_use_rewarded";
    public static final String ADS_APP_UNIT_HEARTS_REWARDED = "ads.app.unit.hearts_rewarded";
    public static final String ADS_APP_TRILHA_START_INTERSTITIAL_ENABLED = "ads.app.trilha_start_interstitial_enabled";
    public static final String ADS_APP_SIMULADO_PAUSE_INTERSTITIAL_ENABLED = "ads.app.simulado_pause_interstitial_enabled";
    public static final String ADS_APP_POWERUP_USE_REWARDED_ENABLED = "ads.app.powerup_use_rewarded_enabled";
    public static final String ADS_APP_HEARTS_REWARDED_ENABLED = "ads.app.hearts_rewarded_enabled";
    public static final String ADS_REWARD_HEARTS_AMOUNT = "ads.reward.hearts_amount";
    public static final String ADS_REWARD_HEARTS_COOLDOWN_MINUTES = "ads.reward.hearts_cooldown_minutes";

    // Seed V90 — eventos de uso (Inteligência, Camada 2): retenção em dias.
    public static final String ANALYTICS_RETENTION_DAYS = "analytics.retention_days";

    // Seed V104 — primeiro anúncio da Trilha após X questões / Y minutos e intersticial na
    // Revisão de erros a cada N questões.
    public static final String ADS_APP_TRILHA_FIRST_AD_AFTER_QUESTIONS = "ads.app.trilha_first_ad_after_questions";
    public static final String ADS_APP_TRILHA_FIRST_AD_AFTER_MINUTES = "ads.app.trilha_first_ad_after_minutes";
    public static final String ADS_APP_REVIEW_INTERSTITIAL_EVERY = "ads.app.review_interstitial_every";
    public static final String ADS_APP_UNIT_REVIEW_INTERSTITIAL = "ads.app.unit.review_interstitial";

    private SettingKeys() {}
}
