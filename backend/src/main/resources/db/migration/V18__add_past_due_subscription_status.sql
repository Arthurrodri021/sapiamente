-- PAST_DUE: pagamento recorrente falhou (webhook PAYMENT_FAILED).
-- A assinatura fica suspensa (sem acesso premium) até um novo PAYMENT_CONFIRMED reativá-la.
--
-- Defensivo: em bancos onde subscriptions.status é o enum subscription_status_enum (V3),
-- adiciona o valor; em bancos onde a coluna é VARCHAR (schema adotado via baseline),
-- não há nada a alterar — strings aceitam 'PAST_DUE' diretamente.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_type WHERE typname = 'subscription_status_enum') THEN
        EXECUTE 'ALTER TYPE subscription_status_enum ADD VALUE IF NOT EXISTS ''PAST_DUE''';
    END IF;
END $$;
