-- Recompensas e presentes (PD-4): calendário de login diário (ciclo de 7 dias, reset ao pular)
-- + presente semanal (voucher de simulado grátis) + marco mensal. Voucher = contador no
-- user_progress (como os corações); a curva 1–7 fica no código; os knobs abaixo são editáveis no admin.

ALTER TABLE user_progress ADD COLUMN IF NOT EXISTS free_simulado_vouchers INTEGER NOT NULL DEFAULT 0;
ALTER TABLE user_progress ADD COLUMN IF NOT EXISTS reward_day_index       INTEGER NOT NULL DEFAULT 0;
ALTER TABLE user_progress ADD COLUMN IF NOT EXISTS reward_total_days      INTEGER NOT NULL DEFAULT 0;

INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('gamification.rewards.daily_base_coins',     '10',  'INT', 'Moedas do dia 1 do calendário (dias 2–6 escalam +5)'),
    ('gamification.rewards.weekly_gift_coins',    '60',  'INT', 'Moedas do presente semanal (dia 7)'),
    ('gamification.rewards.weekly_voucher_count', '1',   'INT', 'Vouchers de simulado grátis no presente semanal (dia 7)'),
    ('gamification.rewards.monthly_bonus_coins',  '200', 'INT', 'Moedas do marco mensal (a cada 30 dias coletados)'),
    ('gamification.rewards.monthly_voucher_count','1',   'INT', 'Vouchers de simulado grátis no marco mensal')
ON CONFLICT (setting_key) DO NOTHING;
