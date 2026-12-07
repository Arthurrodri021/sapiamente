-- Registro de resgates de cupom (ledger). Uma linha por (cupom, usuário): impede o
-- mesmo usuário resgatar o mesmo cupom mais de uma vez. used_count em `coupons` é o agregado.
CREATE TABLE coupon_redemptions (
    redemption_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    coupon_id     UUID NOT NULL REFERENCES coupons(coupon_id) ON DELETE CASCADE,
    user_id       UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    plan_id       VARCHAR(40),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_coupon_user UNIQUE (coupon_id, user_id)
);

COMMENT ON TABLE coupon_redemptions IS 'Resgates de cupom; UNIQUE(coupon_id,user_id) garante 1 uso por usuário.';
