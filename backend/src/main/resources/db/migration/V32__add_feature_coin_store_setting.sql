-- Feature flag real (editável no painel admin, aparece no editor genérico de
-- parâmetros): liga/desliga a Loja de moedas para os alunos.
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('feature.coin_store_enabled', 'true', 'BOOL', 'Exibir a Loja de moedas (pacotes) para os alunos');
