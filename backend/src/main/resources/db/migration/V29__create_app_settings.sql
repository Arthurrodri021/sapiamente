-- Configurações editáveis em runtime (Admin → Configurações). Substitui constantes
-- estáticas por parâmetros parametrizáveis sem deploy. value sempre VARCHAR; o tipo
-- lógico fica em value_type e a leitura tipada acontece no SettingsService.
CREATE TABLE app_settings (
    setting_key   VARCHAR(80) PRIMARY KEY,
    setting_value VARCHAR(255) NOT NULL,
    value_type    VARCHAR(20)  NOT NULL,   -- INT | STRING | BOOL | ENUM
    description   VARCHAR(255),
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_by    VARCHAR(255)
);

COMMENT ON TABLE app_settings IS 'Parâmetros de configuração editáveis em runtime pelo admin.';
COMMENT ON COLUMN app_settings.value_type IS 'Tipo lógico do setting_value: INT | STRING | BOOL | ENUM.';

-- Seeds da Fase 8 (Gamificação + Economia)
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('gamification.timezone',                      'America/Sao_Paulo', 'STRING', 'Fuso para janelas de desafio/ranking/corações'),
    ('gamification.challenge.reset_interval_hours','5',                 'INT',    'Intervalo de reset dos desafios (horas)'),
    ('gamification.ranking.tiebreaker',            'COINS',             'ENUM',   'Critério de desempate: COINS | STREAK | LAST_ACTIVITY | NAME'),
    ('gamification.ranking.page_size',             '50',                'INT',    'Tamanho de página do ranking'),
    ('gamification.simulado.free_cost_coins',      '150',               'INT',    'Custo em moedas por simulado (usuário Free)'),
    ('gamification.roleta.filters_premium_only',   'true',              'BOOL',   'Filtros da Roleta exclusivos do Premium'),
    ('gamification.hearts.max',                    '5',                 'INT',    'Máximo de corações (vidas) do usuário Free'),
    ('gamification.hearts.reset_interval_hours',   '5',                 'INT',    'Intervalo de recarga dos corações (horas)'),
    ('gamification.coins.daily_login',             '10',                'INT',    'Moedas concedidas no bônus de login diário'),
    ('gamification.coins.roleta_per_correct',      '4',                 'INT',    'Moedas por acerto na Roleta');
