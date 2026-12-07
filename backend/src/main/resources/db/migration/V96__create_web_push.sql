-- Notificações push no navegador (Web Push W3C + VAPID).
--
-- web_push_subscriptions: uma linha por assinatura de navegador (PushSubscription do Service Worker).
-- O endpoint é único: se o mesmo navegador assinar logado com outra conta, a linha migra para o novo
-- usuário (upsert por endpoint). Endpoint expirado (HTTP 404/410 no envio) é apagado pelo backend.
CREATE TABLE web_push_subscriptions (
    id            UUID         PRIMARY KEY,
    user_id       UUID         NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    endpoint      TEXT         NOT NULL,              -- URL do push service (FCM, Mozilla, Apple...)
    p256dh        VARCHAR(200) NOT NULL,              -- chave pública ECDH do navegador (base64url)
    auth          VARCHAR(100) NOT NULL,              -- segredo de autenticação (base64url, 16 bytes)
    user_agent    VARCHAR(500),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_used_at  TIMESTAMPTZ,                        -- último envio aceito pelo push service
    CONSTRAINT uq_web_push_endpoint UNIQUE (endpoint)
);

CREATE INDEX idx_web_push_subscriptions_user ON web_push_subscriptions (user_id);

-- notification_log: registro de cada notificação enviada, para nunca repetir a mesma (dedup).
-- dedup_key define a "janela": ex. a data do dia (lembrete diário) ou o instante da recarga de corações.
CREATE TABLE notification_log (
    id         UUID         PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    type       VARCHAR(50)  NOT NULL,                -- STREAK_AT_RISK | HEARTS_REFILLED | DAILY_CHALLENGE | ...
    dedup_key  VARCHAR(150) NOT NULL,
    sent_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_notification_log UNIQUE (user_id, type, dedup_key)
);

-- Preferências novas de notificação (default ligadas, como as demais).
ALTER TABLE user_preferences ADD COLUMN notify_hearts          BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE user_preferences ADD COLUMN notify_daily_challenge BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE user_preferences ADD COLUMN notify_exams           BOOLEAN NOT NULL DEFAULT TRUE;
