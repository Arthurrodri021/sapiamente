-- Custo em corações para iniciar uma Maratona (Free; Premium não paga). Editável no admin (app_settings).
-- Sem esta linha o backend ainda usa o default (1) via SettingsService.getInt; o seed serve para aparecer
-- no editor de configurações do admin.
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('gamification.marathon.start_hearts_cost', '1', 'INT', 'Corações para iniciar a Maratona (Free); Premium não paga.')
ON CONFLICT (setting_key) DO NOTHING;
