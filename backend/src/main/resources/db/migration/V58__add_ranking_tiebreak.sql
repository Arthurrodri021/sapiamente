-- Ranking: score passou a ser a pontuação AMIGÁVEL (ex.: 10 por acerto → 0..50 no desafio diário).
-- A velocidade (e outros critérios) saem do número exibido e viram desempate: mesmo score, menor
-- tiebreak fica na frente (ex.: quem resolveu mais rápido).
ALTER TABLE ranking_entries ADD COLUMN tiebreak BIGINT NOT NULL DEFAULT 0;

DROP INDEX IF EXISTS idx_ranking_board_cycle_score;
CREATE INDEX idx_ranking_board_cycle_rank ON ranking_entries (board, cycle, score DESC, tiebreak ASC);
