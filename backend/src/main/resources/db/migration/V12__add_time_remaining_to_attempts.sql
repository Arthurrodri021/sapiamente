-- Armazena o tempo restante quando o usuário pausa o simulado.
-- NULL = tentativa ainda não pausada (usar duração total ao retomar).
ALTER TABLE exam_attempts
ADD COLUMN time_remaining_seconds INTEGER;
