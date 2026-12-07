-- Origem do cadastro (divulgação): de onde o usuário veio quando criou a conta.
-- Capturada no navegador ao chegar no site (parâmetros utm_* ou site de referência) e enviada no
-- cadastro (senha ou Google). NULL = cadastro direto / sem informação (inclui contas antigas).
ALTER TABLE users ADD COLUMN signup_source   VARCHAR(100);
ALTER TABLE users ADD COLUMN signup_medium   VARCHAR(100);
ALTER TABLE users ADD COLUMN signup_campaign VARCHAR(150);
ALTER TABLE users ADD COLUMN signup_referrer VARCHAR(255);

CREATE INDEX idx_users_signup_source ON users(signup_source);
