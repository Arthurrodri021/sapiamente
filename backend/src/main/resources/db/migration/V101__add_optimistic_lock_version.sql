-- Trava otimista (auditoria de segurança 2026-11-02, A3).
-- user_progress concentra moedas/corações/vouchers/XP e era atualizado por read-modify-write:
-- requisições concorrentes (ex.: duas compras com saldo para uma) passavam juntas. Com a coluna de
-- versão, o Hibernate rejeita a escrita concorrente (409) em vez de sobrescrever.
ALTER TABLE user_progress ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- coupons.used_count tinha o mesmo problema (max_uses estourado por resgates simultâneos).
ALTER TABLE coupons ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
