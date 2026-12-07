CREATE TYPE billing_cycle_enum AS ENUM ('NONE', 'MONTHLY', 'ANNUAL');

CREATE TABLE plans (
    plan_id       VARCHAR(50)        PRIMARY KEY,
    name          VARCHAR(100)       NOT NULL,
    price         NUMERIC(10, 2)     NOT NULL DEFAULT 0,
    billing_cycle billing_cycle_enum NOT NULL DEFAULT 'NONE',
    active        BOOLEAN            NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

COMMENT ON TABLE plans IS 'Planos de assinatura disponíveis.';
COMMENT ON COLUMN plans.plan_id IS 'Identificador string do plano: free | premium-monthly | premium-annual.';
COMMENT ON COLUMN plans.billing_cycle IS 'Ciclo de cobrança: NONE | MONTHLY | ANNUAL.';

CREATE TABLE plan_features (
    plan_feature_id SERIAL      PRIMARY KEY,
    plan_id         VARCHAR(50) NOT NULL REFERENCES plans(plan_id) ON DELETE CASCADE,
    feature         TEXT        NOT NULL
);

COMMENT ON TABLE plan_features IS 'Recursos exibidos por plano na tela de upgrade (texto descritivo).';

CREATE TABLE feature_limits (
    plan_id     VARCHAR(50)  NOT NULL REFERENCES plans(plan_id) ON DELETE CASCADE,
    feature_key VARCHAR(100) NOT NULL,
    int_value   INTEGER,
    bool_value  BOOLEAN,
    PRIMARY KEY (plan_id, feature_key)
);

COMMENT ON TABLE feature_limits IS 'Limites e flags funcionais por plano, consumidos pelo PlanFeatureService.';
COMMENT ON COLUMN feature_limits.feature_key IS 'Ex: max_history_entries | shows_ads | unlimited_exams.';
COMMENT ON COLUMN feature_limits.int_value IS 'Valor inteiro quando aplicável (ex: 3, 2147483647).';
COMMENT ON COLUMN feature_limits.bool_value IS 'Flag booleana quando aplicável.';

INSERT INTO plans (plan_id, name, price, billing_cycle) VALUES
    ('free',            'Gratuito',       0.00,   'NONE'),
    ('premium-monthly', 'Premium Mensal', 29.90,  'MONTHLY'),
    ('premium-annual',  'Premium Anual',  239.90, 'ANNUAL');

INSERT INTO plan_features (plan_id, feature) VALUES
    ('free',            'Simulados básicos'),
    ('free',            'Dashboard básico'),
    ('free',            'Histórico dos últimos 3 resultados'),
    ('free',            'Anúncios'),
    ('premium-monthly', 'Sem anúncios'),
    ('premium-monthly', 'Simulados ilimitados'),
    ('premium-monthly', 'Histórico completo'),
    ('premium-monthly', 'Dashboard avançado'),
    ('premium-monthly', 'Análise por disciplina'),
    ('premium-monthly', 'Ranking completo'),
    ('premium-annual',  'Sem anúncios'),
    ('premium-annual',  'Simulados ilimitados'),
    ('premium-annual',  'Histórico completo'),
    ('premium-annual',  'Dashboard avançado'),
    ('premium-annual',  'Análise por disciplina'),
    ('premium-annual',  'Ranking completo'),
    ('premium-annual',  'Desconto de 33%');

INSERT INTO feature_limits (plan_id, feature_key, int_value, bool_value) VALUES
    ('free',            'max_history_entries', 3,          NULL),
    ('free',            'shows_ads',           NULL,       TRUE),
    ('free',            'unlimited_exams',     NULL,       FALSE),
    ('free',            'full_history',        NULL,       FALSE),
    ('free',            'advanced_dashboard',  NULL,       FALSE),
    ('free',            'subject_analysis',    NULL,       FALSE),
    ('free',            'full_ranking',        NULL,       FALSE),
    ('premium-monthly', 'max_history_entries', 2147483647, NULL),
    ('premium-monthly', 'shows_ads',           NULL,       FALSE),
    ('premium-monthly', 'unlimited_exams',     NULL,       TRUE),
    ('premium-monthly', 'full_history',        NULL,       TRUE),
    ('premium-monthly', 'advanced_dashboard',  NULL,       TRUE),
    ('premium-monthly', 'subject_analysis',    NULL,       TRUE),
    ('premium-monthly', 'full_ranking',        NULL,       TRUE),
    ('premium-annual',  'max_history_entries', 2147483647, NULL),
    ('premium-annual',  'shows_ads',           NULL,       FALSE),
    ('premium-annual',  'unlimited_exams',     NULL,       TRUE),
    ('premium-annual',  'full_history',        NULL,       TRUE),
    ('premium-annual',  'advanced_dashboard',  NULL,       TRUE),
    ('premium-annual',  'subject_analysis',    NULL,       TRUE),
    ('premium-annual',  'full_ranking',        NULL,       TRUE);
