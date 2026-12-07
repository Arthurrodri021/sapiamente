-- Fundação de ranking (Desafios/Gamificação): leaderboard genérico por "board" (a dinâmica) e
-- "cycle" (a janela: dia/semana/mês). Cada dinâmica registra pontuações aqui; a consulta devolve
-- o top N + a posição do usuário. Uma linha por (board, cycle, usuário) — o ciclo isola cada janela.
CREATE TABLE ranking_entries (
    ranking_entry_id UUID        PRIMARY KEY,
    board      VARCHAR(40)  NOT NULL,
    cycle      VARCHAR(20)  NOT NULL,
    user_id    UUID         NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    score      BIGINT       NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_ranking_board_cycle_user UNIQUE (board, cycle, user_id)
);

-- Consulta principal: top N de um board/ciclo por score desc.
CREATE INDEX idx_ranking_board_cycle_score ON ranking_entries (board, cycle, score DESC);
