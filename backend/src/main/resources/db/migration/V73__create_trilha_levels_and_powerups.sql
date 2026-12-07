-- ════════════════════════════════════════════════════════════════════════════
--  Gamificação da Trilha: Nível da Trilha (global + por trilha) e Power-ups.
--  O power-up é sorteado ao subir de nível POR TRILHA (o global fica p/ ranking futuro).
-- ════════════════════════════════════════════════════════════════════════════

-- Nível global da Trilha (por usuário): soma de acertos de todas as trilhas.
ALTER TABLE user_progress ADD COLUMN trilha_level   INTEGER NOT NULL DEFAULT 1;
ALTER TABLE user_progress ADD COLUMN trilha_correct INTEGER NOT NULL DEFAULT 0;

-- Nível por trilha/matéria: progressão independente de cada trilha (key = id da trilha na Roleta).
CREATE TABLE user_trilha_levels (
    user_id       UUID        NOT NULL,
    trilha_key    VARCHAR(160) NOT NULL,
    level         INTEGER     NOT NULL DEFAULT 1,
    correct_count INTEGER     NOT NULL DEFAULT 0,
    updated_at    TIMESTAMPTZ,
    PRIMARY KEY (user_id, trilha_key)
);

-- Catálogo de power-ups (parametrizável pelo admin no futuro).
CREATE TABLE power_ups (
    code        VARCHAR(60)  PRIMARY KEY,
    name        VARCHAR(120) NOT NULL,
    description VARCHAR(400),
    icon        VARCHAR(60),
    rarity      VARCHAR(20)  NOT NULL DEFAULT 'COMMON',  -- COMMON | RARE | EPIC
    weight      INTEGER      NOT NULL DEFAULT 100,        -- peso no sorteio ponderado
    free_only   BOOLEAN      NOT NULL DEFAULT FALSE,      -- só sorteia para plano Free (ex.: coração)
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    position    INTEGER      NOT NULL DEFAULT 0
);

-- Inventário do usuário (quantidade acumulável por power-up, compartilhada entre trilhas).
CREATE TABLE user_power_ups (
    user_id       UUID        NOT NULL,
    power_up_code VARCHAR(60) NOT NULL,
    quantity      INTEGER     NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, power_up_code)
);

-- Ledger de concessões: registra cada power-up ganho no level-up; sustenta o "dobrar via AD" idempotente.
CREATE TABLE power_up_grants (
    id            UUID        PRIMARY KEY,
    user_id       UUID        NOT NULL,
    power_up_code VARCHAR(60) NOT NULL,
    base_quantity INTEGER     NOT NULL,
    doubled       BOOLEAN     NOT NULL DEFAULT FALSE,
    trilha_key    VARCHAR(160),
    trilha_level  INTEGER,
    created_at    TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_power_up_grants_user ON power_up_grants(user_id);

-- Seed dos 4 power-ups iniciais.
INSERT INTO power_ups (code, name, description, icon, rarity, weight, free_only, position) VALUES
 ('skip_question', 'Pular questão',       'Pula a questão atual sem perder coração.',                            'skip_next',  'COMMON', 100, FALSE, 1),
 ('reveal_answer', 'Responder a questão', 'Revela a alternativa correta e o comentário da questão.',             'lightbulb',  'RARE',    55, FALSE, 2),
 ('remove_wrong',  'Remover incorretas',  'Elimina 3 alternativas erradas — sobra a correta e uma incorreta.',   'filter_alt', 'RARE',    55, FALSE, 3),
 ('extra_heart',   'Dar um coração',      'Recupera 1 coração (somente plano Free).',                            'favorite',   'COMMON', 100, TRUE,  4);
