-- Ligas semanais (estilo Duolingo) com SALAS/COORTES de ~30.
-- Cada usuário pertence a uma divisão (tier 0=Bronze .. 5=Diamante) em league_memberships (persiste
-- entre semanas). A cada semana, dentro do tier, os usuários ativos são empacotados em SALAS de ~30
-- (league_placements: uma linha por usuário+semana). O XP semanal (board LEAGUE_XP em ranking_entries)
-- ranqueia DENTRO da sala; na virada da semana o LeagueResetJob promove os primeiros e rebaixa os
-- últimos de CADA sala.

-- Divisão atual (persistente) de cada usuário. Uma linha por usuário.
CREATE TABLE league_memberships (
    user_id           UUID        PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    tier              SMALLINT    NOT NULL DEFAULT 0,
    last_result       VARCHAR(20),          -- PROMOTED | STAYED | RELEGATED
    last_result_cycle VARCHAR(20),          -- ciclo semanal (AAAA-Www) que produziu last_result
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_league_memberships_tier ON league_memberships (tier);
CREATE INDEX idx_league_memberships_result_cycle ON league_memberships (last_result_cycle);

-- Alocação em sala por semana (a "sala de 30"). Uma linha por usuário+ciclo.
CREATE TABLE league_placements (
    user_id   UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    cycle     VARCHAR(20) NOT NULL,         -- semana ISO (AAAA-Www)
    tier      SMALLINT    NOT NULL,         -- divisão da sala naquela semana
    cohort    INTEGER     NOT NULL,         -- número da sala dentro do (tier, cycle), 0-based
    placed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_league_placements PRIMARY KEY (user_id, cycle)
);

-- Placar de uma sala e empacotamento de novas salas usam este índice.
CREATE INDEX idx_league_placements_room ON league_placements (cycle, tier, cohort);

-- Parâmetros editáveis no admin (quantos sobem/descem por sala e o tamanho da sala).
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('gamification.league.promote_count',  '7',  'INT', 'Quantos usuarios sobem de divisao por sala a cada semana'),
    ('gamification.league.relegate_count', '5',  'INT', 'Quantos usuarios descem de divisao por sala a cada semana'),
    ('gamification.league.cohort_size',    '30', 'INT', 'Tamanho da sala (coorte) de cada divisao por semana')
ON CONFLICT (setting_key) DO NOTHING;
