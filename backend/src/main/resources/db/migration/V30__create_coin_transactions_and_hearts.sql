-- Ledger de moedas: histórico imutável de créditos/débitos. user_progress.coins
-- continua como saldo em cache; este ledger é a trilha de auditoria/histórico.
CREATE TABLE coin_transactions (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id       UUID NOT NULL REFERENCES users(user_id),
    amount        INTEGER NOT NULL,        -- + crédito / - débito
    type          VARCHAR(40) NOT NULL,    -- PURCHASE | SIMULADO_SPEND | ROLETA_REWARD | CHALLENGE_REWARD | ACHIEVEMENT_REWARD | DAILY_LOGIN | REFUND | ADMIN_ADJUST
    reference     VARCHAR(120),            -- examId / attemptId / paymentId / challengeCode...
    balance_after INTEGER NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_coin_tx_user_date ON coin_transactions(user_id, created_at DESC);

COMMENT ON TABLE coin_transactions IS 'Histórico de transações de moedas; saldo corrente espelhado em user_progress.coins.';
COMMENT ON COLUMN coin_transactions.type IS 'PURCHASE | SIMULADO_SPEND | ROLETA_REWARD | CHALLENGE_REWARD | ACHIEVEMENT_REWARD | DAILY_LOGIN | REFUND | ADMIN_ADJUST.';

-- Janela de recarga dos corações (vidas) por usuário. NULL = corações cheios
-- (sem janela ativa); ao gastar o primeiro coração estando cheio, agenda-se a
-- recarga para now + intervalo configurado.
ALTER TABLE user_progress ADD COLUMN hearts_reset_at TIMESTAMP WITH TIME ZONE;

COMMENT ON COLUMN user_progress.hearts_reset_at IS 'Quando os corações do usuário serão reabastecidos ao máximo. NULL = cheios.';
