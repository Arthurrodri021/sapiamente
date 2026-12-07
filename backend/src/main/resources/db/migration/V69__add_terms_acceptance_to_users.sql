-- Aceite dos Termos de Uso / Política de Privacidade (LGPD).
-- Guarda quando e qual versão dos termos o usuário aceitou. NULL = ainda não aceitou
-- (usuários existentes e login Google verão o modal de aceite no próximo acesso).
ALTER TABLE users ADD COLUMN terms_accepted_at timestamptz;
ALTER TABLE users ADD COLUMN terms_version     varchar(20);
