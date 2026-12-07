-- Motor do aluno para os desafios/metas do admin (tabela `challenges`, V49).
-- Progresso por usuário × meta × CICLO (chave de período: dia p/ DAILY, semana ISO p/ WEEKLY).
-- O reset é LAZY: cada novo ciclo = nova chave = nova linha começando em 0 (sem cron). A recompensa
-- (XP/moedas) é creditada uma única vez ao concluir — `completed_at` marca a conclusão (idempotência).

CREATE TABLE user_challenges (
    id            UUID        PRIMARY KEY,
    user_id       UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    challenge_id  UUID        NOT NULL REFERENCES challenges(challenge_id) ON DELETE CASCADE,
    cycle         VARCHAR(20) NOT NULL,                 -- ex.: '2026-07-16' (dia) | '2026-W29' (semana)
    progress      INTEGER     NOT NULL DEFAULT 0,
    completed_at  TIMESTAMPTZ,                          -- preenchido ao bater a meta (recompensa creditada)
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_challenge_cycle UNIQUE (user_id, challenge_id, cycle)
);

CREATE INDEX idx_user_challenge_lookup ON user_challenges (user_id, challenge_id, cycle);
