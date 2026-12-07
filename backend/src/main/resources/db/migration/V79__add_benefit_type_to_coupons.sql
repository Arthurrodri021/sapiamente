-- Cupons com benefício direto (além do desconto %): o admin escolhe o tipo e o valor.
--   DISCOUNT       -> benefit_value = % de desconto no checkout do plano (espelha discount_pct)
--   COINS          -> benefit_value = moedas creditadas
--   PREMIUM_DAYS   -> benefit_value = dias de Premium (cortesia com expiração)
--   HEARTS         -> benefit_value = corações creditados (só Free)
--   FREE_SIMULADO  -> benefit_value = vouchers de simulado grátis
ALTER TABLE coupons ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'DISCOUNT';
ALTER TABLE coupons ADD COLUMN benefit_value INTEGER NOT NULL DEFAULT 0;
UPDATE coupons SET benefit_value = discount_pct;

-- discount_pct passa a valer 0 nos cupons que não são de desconto.
ALTER TABLE coupons DROP CONSTRAINT IF EXISTS coupons_discount_pct_check;
ALTER TABLE coupons ADD CONSTRAINT coupons_discount_pct_check CHECK (discount_pct BETWEEN 0 AND 100);
ALTER TABLE coupons ADD CONSTRAINT coupons_benefit_value_check CHECK (benefit_value >= 0);
