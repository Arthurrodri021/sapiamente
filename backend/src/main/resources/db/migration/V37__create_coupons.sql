-- Cupons de desconto gerenciados pela Área do Administrador (tela Cupons).
-- discount_pct = desconto em % sobre o checkout; used_count = quantas vezes foi resgatado.
-- A aplicação no checkout (resgate) ainda NÃO está integrada ao gateway — ver TODO de billing.
CREATE TABLE coupons (
    coupon_id    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code         VARCHAR(40) NOT NULL UNIQUE,
    discount_pct INTEGER NOT NULL CHECK (discount_pct BETWEEN 1 AND 100),
    max_uses     INTEGER NOT NULL CHECK (max_uses > 0),
    used_count   INTEGER NOT NULL DEFAULT 0,
    valid_until  DATE NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

COMMENT ON TABLE coupons IS 'Cupons de desconto (admin). used_count incrementa no resgate (integração de checkout pendente).';
