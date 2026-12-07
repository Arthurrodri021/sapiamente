-- Controle de versão do app mobile (force update gate). O app chama GET /api/app/version
-- ao abrir; se a sua versão for menor que a mínima suportada, é bloqueado e encaminhado à loja.
-- Editável pelo admin (Admin → Configurações) sem novo deploy do backend.
--
-- Android-first (o app nasce Android). iOS pode ganhar chaves mobile.ios.* no futuro.
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('mobile.android.min_version',    '1.0.0',
        'STRING', 'Versão mínima do app Android aceita; abaixo disso o app bloqueia e exige atualização'),
    ('mobile.android.latest_version', '1.0.2',
        'STRING', 'Versão mais recente publicada do app Android (usada para sugerir atualização opcional)'),
    ('mobile.android.update_url',     'https://play.google.com/store/apps/details?id=com.sapiamente.sapiamente_app',
        'STRING', 'Link da loja para onde o app encaminha quando a atualização é exigida'),
    ('mobile.android.update_message', 'Esta versão do app saiu de circulação. Atualize para continuar.',
        'STRING', 'Mensagem exibida na tela de atualização obrigatória do app');
