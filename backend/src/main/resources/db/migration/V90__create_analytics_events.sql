-- Camada 2 da Inteligência: eventos de navegação (telas vistas, paywalls, planos, checkout, saídas do
-- simulado) enviados pelo site — e, depois, pelo app — para responder o que o banco sozinho não vê.
-- Só chegam eventos de quem aceitou os cookies de medição. Catálogo fechado no backend
-- (AnalyticsEventCatalog); propriedades saneadas (poucas chaves, valores curtos, nada de texto livre).
--
-- user_id: preenchido pelo backend a partir do token (nunca pelo cliente); NULL = visitante sem login.
-- anonymous_id: id aleatório do navegador (localStorage), liga as visitas antes e depois do cadastro.
-- Excluir a conta apaga os eventos dela (ON DELETE CASCADE). Retenção: analytics.retention_days.
CREATE TABLE analytics_events (
    id            BIGSERIAL    PRIMARY KEY,
    user_id       UUID         REFERENCES users(user_id) ON DELETE CASCADE,
    anonymous_id  VARCHAR(64),
    session_id    VARCHAR(64),
    event         VARCHAR(40)  NOT NULL,
    path          VARCHAR(200),
    properties    JSONB,
    platform      VARCHAR(20)  NOT NULL,
    client_at     TIMESTAMP WITH TIME ZONE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_analytics_events_event_created ON analytics_events(event, created_at);
CREATE INDEX idx_analytics_events_user_created  ON analytics_events(user_id, created_at);
CREATE INDEX idx_analytics_events_created       ON analytics_events(created_at);

INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('analytics.retention_days', '365', 'INT', 'Eventos de uso (Inteligência): apagados após N dias (mínimo 30)');
