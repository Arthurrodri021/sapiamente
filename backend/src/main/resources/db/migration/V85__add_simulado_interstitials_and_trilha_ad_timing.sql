-- AdMob (app): intersticial ao ABRIR o simulado (novo) e ao CONCLUIR (já existia), cada um com
-- liga-desliga próprio, e a Trilha passa a oferecer o intersticial premiado por TEMPO.
--
-- Trilha: oferece o anúncio entre questões quando passar N minutos desde o último (ou desde o
-- começo da sessão) OU a cada N questões — o que vier primeiro; 0 desliga cada critério.
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('ads.app.unit.simulado_start_interstitial',   'ca-app-pub-5142653450969334/7967794311', 'STRING', 'App: bloco Intersticial ao abrir o simulado (formato Intersticial)'),
    ('ads.app.simulado_start_interstitial_enabled', 'true', 'BOOL', 'App: intersticial ao abrir o simulado (antes do cronômetro)'),
    ('ads.app.simulado_end_interstitial_enabled',   'true', 'BOOL', 'App: intersticial ao concluir o simulado (antes do resultado)'),
    ('ads.app.trilha_interstitial_minutes',         '3',    'INT',  'App: intersticial premiado na Trilha a cada N minutos (0 = desliga por tempo)');

-- Por tempo vira o padrão da Trilha: o "a cada N questões" só é desligado se ainda está no padrão.
UPDATE app_settings SET setting_value = '0' WHERE setting_key = 'ads.app.trilha_interstitial_every' AND setting_value = '5';
UPDATE app_settings
   SET description = 'App: intersticial premiado na Trilha a cada N questões (0 = desliga por questões)'
 WHERE setting_key = 'ads.app.trilha_interstitial_every';
