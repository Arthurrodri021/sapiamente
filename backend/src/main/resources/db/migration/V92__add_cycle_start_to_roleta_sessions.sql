-- Trilha: permitir REFAZER uma trilha concluída (ou recomeçar do zero).
-- Uma sessão com cycle_start = true abre um novo "ciclo" da trilha para o usuário: o progresso
-- (% concluído) e as questões já respondidas passam a contar só a partir dela. As sessões
-- anteriores continuam no banco (estatísticas/conquistas seguem usando todo o histórico).
ALTER TABLE roleta_sessions
    ADD COLUMN IF NOT EXISTS cycle_start BOOLEAN NOT NULL DEFAULT FALSE;
