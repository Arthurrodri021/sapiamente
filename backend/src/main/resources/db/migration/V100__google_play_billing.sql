-- Assinatura Premium pelo Google Play Billing (app Android).
--
-- 1) Cada plano pago aponta para o produto de assinatura correspondente no Play Console.
--    O app lista os planos em GET /api/plans e consulta no Play os produtos com esses ids.
ALTER TABLE plans ADD COLUMN google_product_id VARCHAR(100);
CREATE UNIQUE INDEX ux_plans_google_product_id ON plans (google_product_id) WHERE google_product_id IS NOT NULL;

UPDATE plans SET google_product_id = 'premium_mensal' WHERE plan_id = 'premium-monthly';
UPDATE plans SET google_product_id = 'premium_anual'  WHERE plan_id = 'premium-annual';

COMMENT ON COLUMN plans.google_product_id IS 'Id do produto de assinatura no Google Play (nulo = plano não vendido no app).';

-- 2) Compras do Play: uma linha por purchaseToken. Garante idempotência (a mesma compra
--    verificada várias vezes não duplica nada), liga o token ao usuário (um token nunca muda
--    de dono) e guarda o último estado sincronizado com a Google Play Developer API.
CREATE TABLE google_play_purchases (
    purchase_id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id               UUID         NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    purchase_token        TEXT         NOT NULL UNIQUE,
    product_id            VARCHAR(100) NOT NULL,
    plan_id               VARCHAR(50),
    order_id              VARCHAR(100),
    linked_purchase_token TEXT,
    state                 VARCHAR(60)  NOT NULL,
    expires_at            TIMESTAMPTZ,
    acknowledged          BOOLEAN      NOT NULL DEFAULT FALSE,
    test_purchase         BOOLEAN      NOT NULL DEFAULT FALSE,
    subscription_id       UUID REFERENCES subscriptions(subscription_id) ON DELETE SET NULL,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX ix_google_play_purchases_user ON google_play_purchases (user_id);

COMMENT ON TABLE google_play_purchases IS 'Compras de assinatura feitas pelo Google Play Billing (app Android).';
COMMENT ON COLUMN google_play_purchases.state IS 'subscriptionState da API subscriptionsv2 (ex.: SUBSCRIPTION_STATE_ACTIVE).';
