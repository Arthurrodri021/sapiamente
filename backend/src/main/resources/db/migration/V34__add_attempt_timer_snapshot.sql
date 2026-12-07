-- Cronômetro do simulado por snapshot (Opção B): o tempo restante é calculado a
-- partir de time_remaining_seconds + tempo decorrido desde timer_updated_at,
-- enquanto timer_running for true (pausado = congelado). Sobrevive a F5 sem
-- depender do timer do cliente.
ALTER TABLE exam_attempts ADD COLUMN timer_updated_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE exam_attempts ADD COLUMN timer_running BOOLEAN NOT NULL DEFAULT TRUE;

-- Tentativas em andamento existentes: ancora o relógio agora para não zerar o tempo.
UPDATE exam_attempts SET timer_updated_at = now()
WHERE status = 'IN_PROGRESS' AND timer_updated_at IS NULL;
