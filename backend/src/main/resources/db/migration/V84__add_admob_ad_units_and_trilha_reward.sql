-- AdMob (app): IDs dos blocos de anúncio editáveis no admin (Admin → Configurações → Anúncios),
-- entregues ao app em GET /api/ads/config (app.units). Trocar um bloco no AdMob não exige
-- nova versão do app — só atualizar aqui. O App ID (ca-app-pub-…~…) NÃO entra: ele vai fixo
-- no AndroidManifest e só muda com uma nova versão do app.
--
-- Cada bloco tem um formato fixo no AdMob; o app pede o formato do ponto de exibição:
--   banner_home                    → Banner              (Banner_tela_inicial)
--   simulado_result_interstitial   → Intersticial        (Prova_resultado)
--   challenge_interstitial         → Intersticial        (reusa Prova_resultado)
--   simulado_rewarded              → Premiado            (Prova_reward)
--   trilha_rewarded_interstitial   → Intersticial premiado (Trilha)
--   powerup_rewarded               → Premiado            (Trilha_recompensa)
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('ads.app.unit.banner_home',                  'ca-app-pub-5142653450969334/8150048135', 'STRING', 'App: bloco Banner da tela Início (formato Banner)'),
    ('ads.app.unit.simulado_result_interstitial', 'ca-app-pub-5142653450969334/7967794311', 'STRING', 'App: bloco Intersticial ao concluir o simulado (formato Intersticial)'),
    ('ads.app.unit.challenge_interstitial',       'ca-app-pub-5142653450969334/7967794311', 'STRING', 'App: bloco Intersticial ao começar um desafio (formato Intersticial)'),
    ('ads.app.unit.simulado_rewarded',            'ca-app-pub-5142653450969334/3370073754', 'STRING', 'App: bloco Premiado do simulado — começar grátis e liberar a nota (formato Premiado)'),
    ('ads.app.unit.trilha_rewarded_interstitial', 'ca-app-pub-5142653450969334/8622400433', 'STRING', 'App: bloco Intersticial premiado da Trilha a cada N questões (formato Intersticial premiado)'),
    ('ads.app.unit.powerup_rewarded',             'ca-app-pub-5142653450969334/5692984760', 'STRING', 'App: bloco Premiado para dobrar o power-up da Trilha (formato Premiado)'),
    ('ads.reward.trilha_coins',                   '5',  'INT', 'App: moedas ganhas ao assistir ao intersticial premiado da Trilha'),
    ('ads.reward.trilha_daily_limit',             '20', 'INT', 'App: quantas recompensas do intersticial premiado da Trilha o Free pode ganhar por dia');

-- O intersticial da Trilha virou intersticial PREMIADO (o Google exige uma recompensa e uma tela
-- de introdução com opção de pular). A mesma chave liga/desliga os dois intersticiais do app.
UPDATE app_settings
   SET description = 'App: intersticiais (fim do simulado, início dos desafios e o premiado da Trilha a cada N questões)'
 WHERE setting_key = 'ads.app.interstitial_enabled';
