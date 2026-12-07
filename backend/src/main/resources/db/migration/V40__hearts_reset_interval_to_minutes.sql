-- Intervalo de recarga das vidas (corações) passa de HORAS para MINUTOS,
-- para permitir controle mais fino (regen curto, testável). Renomeia a chave e
-- converte o valor atual (×60: 1 hora → 60 minutos) para preservar a duração efetiva.
-- O admin pode então baixar para poucos minutos na tela de Configurações.
UPDATE app_settings
   SET setting_key   = 'gamification.hearts.reset_interval_minutes',
       setting_value = (setting_value::int * 60)::text,
       description   = 'Intervalo de recarga dos corações (minutos)'
 WHERE setting_key = 'gamification.hearts.reset_interval_hours';
