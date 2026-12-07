-- Anúncios do app (Trilha e Revisar meus erros).
--
-- 1) Trilha: o intersticial do COMEÇO da partida sai. O primeiro anúncio passa a vir depois de
--    X questões OU Y minutos (o que vier primeiro; 0 desliga cada critério). Depois dele segue a
--    cadência normal (trilha_interstitial_every / trilha_interstitial_minutes).
-- 2) Trilha: intervalo padrão entre anúncios por tempo sobe de 3 para 5 minutos (só se ainda
--    estiver no padrão antigo — não sobrescreve um valor ajustado no admin).
-- 3) Revisar meus erros: intersticial a cada N questões revisadas (0 = desligado), com bloco
--    próprio (vazio = reaproveita o bloco intersticial da Trilha).
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('ads.app.trilha_first_ad_after_questions', '5', 'INT',  'App: primeiro anúncio da Trilha após N questões (0 = desliga por questões)'),
    ('ads.app.trilha_first_ad_after_minutes',   '3', 'INT',  'App: primeiro anúncio da Trilha após N minutos (0 = desliga por tempo)'),
    ('ads.app.review_interstitial_every',       '5', 'INT',  'App: intersticial na Revisão de erros a cada N questões (0 = desliga)'),
    ('ads.app.unit.review_interstitial',        '',  'STRING', 'App: bloco Intersticial da Revisão de erros (vazio = usa o da Trilha)')
ON CONFLICT (setting_key) DO NOTHING;

-- O app novo não mostra mais o anúncio do começo; desligar também protege as versões antigas.
UPDATE app_settings SET setting_value = 'false' WHERE setting_key = 'ads.app.trilha_start_interstitial_enabled';

UPDATE app_settings SET setting_value = '5'
 WHERE setting_key = 'ads.app.trilha_interstitial_minutes' AND setting_value = '3';
