-- Os produtos de assinatura foram criados no Play Console como premium_monthly/premium_annual
-- (a V100 previa premium_mensal/premium_anual). Ids do Play não podem ser renomeados nem
-- reaproveitados, então o banco passa a seguir o que existe no Play.
UPDATE plans SET google_product_id = 'premium_monthly' WHERE plan_id = 'premium-monthly';
UPDATE plans SET google_product_id = 'premium_annual'  WHERE plan_id = 'premium-annual';
