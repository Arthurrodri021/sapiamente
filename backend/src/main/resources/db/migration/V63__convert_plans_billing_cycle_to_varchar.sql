-- Converte plans.billing_cycle de ENUM nativo (billing_cycle_enum) para VARCHAR.
--
-- A entidade JPA Plan mapeia billingCycle como String. Com a coluna sendo um enum nativo do Postgres,
-- o SELECT funciona (enum -> texto é implícito), mas o UPDATE (save do plano no admin de economia)
-- falha: "column billing_cycle is of type billing_cycle_enum but expression is of type character
-- varying" — varchar -> enum não tem cast implícito. Espelha a V28 (questions.language/question_type).
--
-- billing_cycle_enum não é usado por nenhuma outra coluna, então o tipo pode ser removido.
-- Idempotente: se a coluna já for varchar (ambiente já corrigido), os ALTERs são no-op e o DROP usa IF EXISTS.

ALTER TABLE plans ALTER COLUMN billing_cycle DROP DEFAULT;
ALTER TABLE plans ALTER COLUMN billing_cycle TYPE varchar(20) USING billing_cycle::text;
ALTER TABLE plans ALTER COLUMN billing_cycle SET DEFAULT 'NONE';

DROP TYPE IF EXISTS billing_cycle_enum;
