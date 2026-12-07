-- AdMob (app): novos pontos de anúncio.
--   - Intersticial ao COMEÇAR a Trilha (e por tempo, quando o intersticial premiado não carregou).
--   - Intersticial ao PAUSAR/sair do simulado (usa o bloco do fim do simulado).
--   - Premiado ao USAR um power-up na Trilha (o power-up só é usado após o vídeo).
--   - Premiado quando os corações acabam: +N corações; o próximo vídeo só libera após N minutos.
--     A recarga por tempo dos corações continua igual (não é alterada por este vídeo).
-- Os blocos novos nascem com os mesmos IDs já usados (formatos compatíveis); trocar no admin
-- quando houver blocos dedicados no AdMob.
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('ads.app.unit.trilha_start_interstitial',      'ca-app-pub-5142653450969334/7967794311', 'STRING', 'App: bloco Intersticial ao começar a Trilha e por tempo (formato Intersticial)'),
    ('ads.app.unit.powerup_use_rewarded',           'ca-app-pub-5142653450969334/5692984760', 'STRING', 'App: bloco Premiado ao usar um power-up na Trilha (formato Premiado)'),
    ('ads.app.unit.hearts_rewarded',                'ca-app-pub-5142653450969334/5692984760', 'STRING', 'App: bloco Premiado para ganhar corações quando acabam (formato Premiado)'),
    ('ads.app.trilha_start_interstitial_enabled',   'true', 'BOOL', 'App: intersticial ao começar a Trilha'),
    ('ads.app.simulado_pause_interstitial_enabled', 'true', 'BOOL', 'App: intersticial ao pausar/sair do simulado'),
    ('ads.app.powerup_use_rewarded_enabled',        'true', 'BOOL', 'App: vídeo premiado ao usar um power-up na Trilha'),
    ('ads.app.hearts_rewarded_enabled',             'true', 'BOOL', 'App: vídeo premiado para ganhar corações quando acabam'),
    ('ads.reward.hearts_amount',                    '5',    'INT',  'App: corações ganhos por vídeo quando os corações acabam'),
    ('ads.reward.hearts_cooldown_minutes',          '5',    'INT',  'App: minutos de espera entre um vídeo de corações e o próximo')
ON CONFLICT (setting_key) DO NOTHING;
