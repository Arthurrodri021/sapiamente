-- Desbloqueio das trilhas (ex-Roleta) por XP: cada trilha na posição i libera quando o XP total
-- do usuário (o mesmo que move a trilha de progresso) atinge i * unlock_xp_per_trilha. Antes o
-- desbloqueio era pela posição na trilha de progresso; agora é por XP, com barra de progresso.
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('gamification.roleta.unlock_xp_per_trilha', '100', 'INT', 'XP por posição para desbloquear cada trilha (Trilha de Questões)')
ON CONFLICT (setting_key) DO NOTHING;
