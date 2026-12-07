-- Anúncios (AdSense na web / AdMob no app): liga-desliga e frequências editáveis pelo admin
-- (Admin → Configurações → Anúncios), sem novo deploy. Expostos ao web e ao app em
-- GET /api/ads/config (público). O gate por plano (só o Free vê anúncio) fica no cliente.
--
-- Defaults: web ligado (mantém o comportamento atual dos slots); app desligado até o AdMob
-- ser integrado e o admin ligar.
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('ads.enabled',                    'true',  'BOOL', 'Anúncios: chave geral (desligada = nenhum anúncio na web nem no app)'),
    ('ads.web.enabled',                'true',  'BOOL', 'Anúncios na web (AdSense)'),
    ('ads.web.banner_enabled',         'true',  'BOOL', 'Web: banner na página (Início, Simulados, resultado, landing)'),
    ('ads.web.sidebar_enabled',        'true',  'BOOL', 'Web: anúncio na coluna lateral (Trilha)'),
    ('ads.web.vignette_enabled',       'true',  'BOOL', 'Web: vinheta (Trilha a cada N questões, início/fim do simulado, início dos desafios)'),
    ('ads.web.trilha_vignette_every',  '5',     'INT',  'Web: vinheta na Trilha a cada N questões respondidas'),
    ('ads.web.vignette_skip_seconds',  '5',     'INT',  'Web: segundos até liberar o botão de fechar a vinheta'),
    ('ads.app.enabled',                'false', 'BOOL', 'Anúncios no app (AdMob)'),
    ('ads.app.banner_enabled',         'true',  'BOOL', 'App: banner na tela Início'),
    ('ads.app.rewarded_enabled',       'true',  'BOOL', 'App: anúncio Premiado (power-up em dobro, simulado grátis, ver nota completa)'),
    ('ads.app.interstitial_enabled',   'true',  'BOOL', 'App: intersticial (Trilha a cada N questões, início dos desafios)'),
    ('ads.app.trilha_interstitial_every', '5',  'INT',  'App: intersticial na Trilha a cada N questões respondidas'),
    ('ads.reward.simulado_start_daily_limit', '3', 'INT', 'App: quantos simulados por dia o Free pode iniciar grátis assistindo ao Premiado');

-- Registro das recompensas concedidas por anúncio Premiado (auditoria, limite diário e métricas).
CREATE TABLE ad_reward_events (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    reward_type  VARCHAR(40) NOT NULL,   -- SIMULADO_START | SCORE_UNLOCK
    reference    VARCHAR(100),           -- examId / attemptId
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_ad_reward_events_user_type ON ad_reward_events(user_id, reward_type, created_at);

-- Nota liberada pelo Premiado: o Free passa a ver a nota completa desta tentativa.
ALTER TABLE exam_attempts ADD COLUMN score_unlocked_at TIMESTAMP WITH TIME ZONE;
