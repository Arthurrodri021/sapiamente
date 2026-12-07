-- Calendário de recompensas "corrido" (semana de segunda a domingo): um registro por dia em que o
-- usuário acessou a plataforma, e se coletou o presente daquele dia. Permite mostrar, para os dias
-- já passados da semana: coletado, "recompensa não coletada" (acessou e não coletou) ou dia perdido
-- (não acessou).
CREATE TABLE user_activity_days (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    activity_date     DATE NOT NULL,                          -- dia no fuso das configurações (BR)
    reward_claimed_at TIMESTAMP WITH TIME ZONE,               -- NULL = não coletou o presente do dia
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_activity_day UNIQUE (user_id, activity_date)
);

COMMENT ON TABLE user_activity_days IS 'Dias em que o usuário acessou a plataforma e se coletou a recompensa diária daquele dia.';

-- Backfill 1: coletas já feitas (ledger de moedas do calendário de recompensas).
INSERT INTO user_activity_days (user_id, activity_date, reward_claimed_at, created_at)
SELECT user_id, (created_at AT TIME ZONE 'America/Sao_Paulo')::date, min(created_at), min(created_at)
FROM coin_transactions
WHERE type = 'DAILY_LOGIN' AND reference LIKE 'daily_reward:%'
GROUP BY user_id, (created_at AT TIME ZONE 'America/Sao_Paulo')::date
ON CONFLICT (user_id, activity_date) DO NOTHING;

-- Backfill 2: a última coleta registrada no progresso (cobre coleta sem linha no ledger).
INSERT INTO user_activity_days (user_id, activity_date, reward_claimed_at, created_at)
SELECT user_id, last_login_bonus_date, now(), now()
FROM user_progress
WHERE last_login_bonus_date IS NOT NULL
ON CONFLICT (user_id, activity_date) DO UPDATE
    SET reward_claimed_at = COALESCE(user_activity_days.reward_claimed_at, EXCLUDED.reward_claimed_at);

-- Backfill 3: último acesso conhecido (sem coleta). Acessos mais antigos não eram registrados por dia.
INSERT INTO user_activity_days (user_id, activity_date, created_at)
SELECT user_id, (max(last_seen_at) AT TIME ZONE 'America/Sao_Paulo')::date, max(last_seen_at)
FROM user_platform_access
GROUP BY user_id
ON CONFLICT (user_id, activity_date) DO NOTHING;
