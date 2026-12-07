-- =============================================================================
-- SCRIPT COMPLETO DO BANCO DE DADOS
-- Plataforma de Simulados — versão consolidada V1–V9
-- Equivalente a rodar todas as migrations Flyway em ordem numa base limpa.
-- =============================================================================


-- =============================================================================
-- V1 — USUÁRIOS, ROLES E VÍNCULO
-- =============================================================================

CREATE TYPE user_status_enum AS ENUM ('ACTIVE', 'INACTIVE');

CREATE TABLE users (
    user_id           UUID             PRIMARY KEY DEFAULT gen_random_uuid(),
    name              VARCHAR(255)     NOT NULL,
    email             VARCHAR(255)     NOT NULL UNIQUE,
    password_hash     VARCHAR(255)     NOT NULL,
    email_verified_at TIMESTAMP WITH TIME ZONE,
    status            user_status_enum NOT NULL DEFAULT 'ACTIVE',
    birth_date        DATE,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_users_email ON users(email);

COMMENT ON TABLE  users                    IS 'Usuários cadastrados na plataforma.';
COMMENT ON COLUMN users.user_id            IS 'UUID primário do usuário.';
COMMENT ON COLUMN users.email              IS 'Email único do usuário.';
COMMENT ON COLUMN users.password_hash      IS 'Hash BCrypt da senha.';
COMMENT ON COLUMN users.email_verified_at  IS 'Quando o email foi verificado. NULL = não verificado.';
COMMENT ON COLUMN users.status             IS 'Status: ACTIVE | INACTIVE.';

CREATE TABLE roles (
    role_id SERIAL      PRIMARY KEY,
    name    VARCHAR(50) NOT NULL UNIQUE
);

COMMENT ON TABLE  roles      IS 'Papéis disponíveis no sistema.';
COMMENT ON COLUMN roles.name IS 'Valores: STUDENT | ADMIN | CONTENT_REVIEWER | TEACHER.';

INSERT INTO roles (name) VALUES
    ('STUDENT'),
    ('ADMIN'),
    ('CONTENT_REVIEWER'),
    ('TEACHER');

CREATE TABLE user_roles (
    user_id UUID    NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    role_id INTEGER NOT NULL REFERENCES roles(role_id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE INDEX idx_user_roles_user_id ON user_roles(user_id);

COMMENT ON TABLE user_roles IS 'Associação many-to-many entre usuários e papéis.';


-- =============================================================================
-- V2 — PLANOS, FEATURES E LIMITES (com seeds)
-- =============================================================================

CREATE TYPE billing_cycle_enum AS ENUM ('NONE', 'MONTHLY', 'ANNUAL');

CREATE TABLE plans (
    plan_id       VARCHAR(50)        PRIMARY KEY,
    name          VARCHAR(100)       NOT NULL,
    price         NUMERIC(10, 2)     NOT NULL DEFAULT 0,
    billing_cycle billing_cycle_enum NOT NULL DEFAULT 'NONE',
    active        BOOLEAN            NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

COMMENT ON TABLE  plans               IS 'Planos de assinatura disponíveis.';
COMMENT ON COLUMN plans.plan_id       IS 'Identificador string do plano: free | premium-monthly | premium-annual.';
COMMENT ON COLUMN plans.billing_cycle IS 'Ciclo de cobrança: NONE | MONTHLY | ANNUAL.';

CREATE TABLE plan_features (
    plan_feature_id SERIAL      PRIMARY KEY,
    plan_id         VARCHAR(50) NOT NULL REFERENCES plans(plan_id) ON DELETE CASCADE,
    feature         TEXT        NOT NULL
);

COMMENT ON TABLE plan_features IS 'Recursos exibidos por plano na tela de upgrade (texto descritivo).';

CREATE TABLE feature_limits (
    plan_id     VARCHAR(50)  NOT NULL REFERENCES plans(plan_id) ON DELETE CASCADE,
    feature_key VARCHAR(100) NOT NULL,
    int_value   INTEGER,
    bool_value  BOOLEAN,
    PRIMARY KEY (plan_id, feature_key)
);

COMMENT ON TABLE  feature_limits             IS 'Limites e flags funcionais por plano, consumidos pelo PlanFeatureService.';
COMMENT ON COLUMN feature_limits.feature_key IS 'Ex: max_history_entries | shows_ads | unlimited_exams.';
COMMENT ON COLUMN feature_limits.int_value   IS 'Valor inteiro quando aplicável (ex: 3, 2147483647).';
COMMENT ON COLUMN feature_limits.bool_value  IS 'Flag booleana quando aplicável.';

INSERT INTO plans (plan_id, name, price, billing_cycle) VALUES
    ('free',            'Gratuito',       0.00,   'NONE'),
    ('premium-monthly', 'Premium Mensal', 29.90,  'MONTHLY'),
    ('premium-annual',  'Premium Anual',  239.90, 'ANNUAL');

INSERT INTO plan_features (plan_id, feature) VALUES
    ('free',            'Simulados básicos'),
    ('free',            'Dashboard básico'),
    ('free',            'Histórico dos últimos 3 resultados'),
    ('free',            'Anúncios'),
    ('premium-monthly', 'Sem anúncios'),
    ('premium-monthly', 'Simulados ilimitados'),
    ('premium-monthly', 'Histórico completo'),
    ('premium-monthly', 'Dashboard avançado'),
    ('premium-monthly', 'Análise por disciplina'),
    ('premium-monthly', 'Ranking completo'),
    ('premium-annual',  'Sem anúncios'),
    ('premium-annual',  'Simulados ilimitados'),
    ('premium-annual',  'Histórico completo'),
    ('premium-annual',  'Dashboard avançado'),
    ('premium-annual',  'Análise por disciplina'),
    ('premium-annual',  'Ranking completo'),
    ('premium-annual',  'Desconto de 33%');

INSERT INTO feature_limits (plan_id, feature_key, int_value, bool_value) VALUES
    ('free',            'max_history_entries', 3,          NULL),
    ('free',            'shows_ads',           NULL,       TRUE),
    ('free',            'unlimited_exams',     NULL,       FALSE),
    ('free',            'full_history',        NULL,       FALSE),
    ('free',            'advanced_dashboard',  NULL,       FALSE),
    ('free',            'subject_analysis',    NULL,       FALSE),
    ('free',            'full_ranking',        NULL,       FALSE),
    ('premium-monthly', 'max_history_entries', 2147483647, NULL),
    ('premium-monthly', 'shows_ads',           NULL,       FALSE),
    ('premium-monthly', 'unlimited_exams',     NULL,       TRUE),
    ('premium-monthly', 'full_history',        NULL,       TRUE),
    ('premium-monthly', 'advanced_dashboard',  NULL,       TRUE),
    ('premium-monthly', 'subject_analysis',    NULL,       TRUE),
    ('premium-monthly', 'full_ranking',        NULL,       TRUE),
    ('premium-annual',  'max_history_entries', 2147483647, NULL),
    ('premium-annual',  'shows_ads',           NULL,       FALSE),
    ('premium-annual',  'unlimited_exams',     NULL,       TRUE),
    ('premium-annual',  'full_history',        NULL,       TRUE),
    ('premium-annual',  'advanced_dashboard',  NULL,       TRUE),
    ('premium-annual',  'subject_analysis',    NULL,       TRUE),
    ('premium-annual',  'full_ranking',        NULL,       TRUE);


-- =============================================================================
-- V3 — ASSINATURAS
-- =============================================================================

CREATE TYPE subscription_status_enum AS ENUM (
    'PENDING',
    'ACTIVE',
    'CANCELLED',
    'EXPIRED',
    'INACTIVE'
);

CREATE TABLE subscriptions (
    subscription_id          UUID                     PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                  UUID                     NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    plan_id                  VARCHAR(50)              NOT NULL REFERENCES plans(plan_id),
    provider                 VARCHAR(50)              NOT NULL DEFAULT 'MOCK',
    provider_subscription_id VARCHAR(255),
    status                   subscription_status_enum NOT NULL DEFAULT 'PENDING',
    started_at               TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    expires_at               TIMESTAMP WITH TIME ZONE,
    cancelled_at             TIMESTAMP WITH TIME ZONE,
    created_at               TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at               TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_subscriptions_user_id ON subscriptions(user_id);
CREATE INDEX idx_subscriptions_status  ON subscriptions(status);

COMMENT ON TABLE  subscriptions                          IS 'Assinaturas dos usuários com provedores de pagamento.';
COMMENT ON COLUMN subscriptions.subscription_id          IS 'UUID da assinatura.';
COMMENT ON COLUMN subscriptions.provider                 IS 'Provedor: ASAAS | STRIPE | MERCADOPAGO | MOCK.';
COMMENT ON COLUMN subscriptions.status                   IS 'Status: PENDING | ACTIVE | CANCELLED | EXPIRED | INACTIVE.';
COMMENT ON COLUMN subscriptions.provider_subscription_id IS 'ID da assinatura no provedor externo (webhook de confirmação).';
COMMENT ON COLUMN subscriptions.expires_at               IS 'Data de expiração prevista. NULL = sem expiração (ex: plano vitalício).';
COMMENT ON COLUMN subscriptions.cancelled_at             IS 'Preenchido quando status = CANCELLED.';


-- =============================================================================
-- V4 — GAMIFICAÇÃO: PROGRESSO, DESEMPENHO POR MATÉRIA E CONQUISTAS (com seeds)
-- =============================================================================

CREATE TABLE user_progress (
    id              UUID    PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID    NOT NULL UNIQUE REFERENCES users(user_id) ON DELETE CASCADE,
    xp              INTEGER NOT NULL DEFAULT 0,
    level           INTEGER NOT NULL DEFAULT 1,
    streak_days     INTEGER NOT NULL DEFAULT 0,
    coins           INTEGER NOT NULL DEFAULT 0,
    lives           INTEGER NOT NULL DEFAULT 5,
    last_study_date DATE,
    updated_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_user_progress_user_id ON user_progress(user_id);

COMMENT ON TABLE  user_progress                 IS 'Progresso do usuário: XP, nível, streak, moedas e vidas.';
COMMENT ON COLUMN user_progress.lives           IS 'Vidas disponíveis para simulados gamificados.';
COMMENT ON COLUMN user_progress.last_study_date IS 'Usada para calcular e resetar streak_days.';

-- accuracy_percentage substitui enum binário WEAK/STRONG:
-- permite gráficos de evolução e derivar status no app (ex: < 50% = fraco).
CREATE TABLE user_subject_performance (
    user_id             UUID          NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    subject             VARCHAR(100)  NOT NULL,
    accuracy_percentage NUMERIC(5, 2) NOT NULL DEFAULT 0.00
        CONSTRAINT chk_accuracy CHECK (accuracy_percentage BETWEEN 0 AND 100),
    total_answered      INTEGER       NOT NULL DEFAULT 0,
    updated_at          TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, subject)
);

COMMENT ON TABLE  user_subject_performance                     IS 'Desempenho por matéria para dashboards. Atualizado após cada tentativa finalizada.';
COMMENT ON COLUMN user_subject_performance.accuracy_percentage IS 'Percentual de acerto (0–100). Derivar WEAK/STRONG na camada de aplicação (< 50 = fraco).';
COMMENT ON COLUMN user_subject_performance.total_answered      IS 'Total de questões respondidas nessa matéria (para calcular a média incremental).';

CREATE TABLE achievements (
    achievement_id SERIAL       PRIMARY KEY,
    code           VARCHAR(100) NOT NULL UNIQUE,
    name           VARCHAR(255) NOT NULL,
    description    TEXT,
    icon           VARCHAR(50),
    xp_reward      INTEGER      NOT NULL DEFAULT 0,
    secret         BOOLEAN      NOT NULL DEFAULT FALSE,
    active         BOOLEAN      NOT NULL DEFAULT TRUE
);

COMMENT ON TABLE  achievements        IS 'Conquistas (badges) disponíveis na plataforma.';
COMMENT ON COLUMN achievements.secret IS 'Conquistas secretas não aparecem na lista antes de desbloqueadas.';
COMMENT ON COLUMN achievements.icon   IS 'Emoji ou código de ícone exibido no card da conquista.';

CREATE TABLE user_achievements (
    user_id        UUID    NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    achievement_id INTEGER NOT NULL REFERENCES achievements(achievement_id) ON DELETE CASCADE,
    unlocked_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, achievement_id)
);

CREATE INDEX idx_user_achievements_user_id ON user_achievements(user_id);

COMMENT ON TABLE user_achievements IS 'Conquistas desbloqueadas por usuário.';

INSERT INTO achievements (code, name, description, icon, xp_reward, secret) VALUES
    ('enem_2023_bronze',      'ENEM 2023 Bronze',      'Completou um simulado ENEM 2023',                    '🏆', 100,  FALSE),
    ('mestre_bhaskara',       'Mestre Bhaskara',        'Acertou 10 questões consecutivas de Matemática',     '🧙', 150,  FALSE),
    ('desafio_historia',      'Desafio História',       'Completou o desafio de História',                    '🏛️', 100,  FALSE),
    ('calculo_i',             'Cálculo I',              'Concluiu a trilha de Cálculo I',                     '🔢', 200,  FALSE),
    ('enem_2024_ouro',        'ENEM 2024 Ouro',         'Completou um simulado ENEM 2024 com 80%+ de acerto', '🥇', 300,  FALSE),
    ('biologia_celular',      'Biologia Celular',       'Acertou 15 questões de Biologia',                   '🔬', 150,  FALSE),
    ('geometria_espacial',    'Geometria Espacial',     'Concluiu a trilha de Geometria Espacial',            '📐', 200,  TRUE),
    ('fisica_quantica',       'Física Quântica',        'Acertou 10 questões difíceis de Física',             '⚛️', 250,  TRUE),
    ('literatura_brasileira', 'Literatura Brasileira',  'Concluiu a trilha de Literatura',                    '📖', 200,  FALSE),
    ('geopolitica',           'Geopolítica',            'Acertou 10 questões de Geopolítica',                 '🌍', 150,  FALSE),
    ('precisao_95',           'Precisão 95%',           'Finalizou um simulado com 95%+ de acerto',           '🎯', 500,  FALSE),
    ('velocidade',            'Velocista',              'Respondeu 50 questões em menos de 30s cada',         '⚡', 300,  FALSE),
    ('streak_30',             'Streak 30 dias',         'Estudou por 30 dias consecutivos',                   '🌟', 500,  FALSE),
    ('diamante',              'Diamante',               'Atingiu o nível Diamante',                           '💎', 1000, FALSE),
    ('decolagem',             'Decolagem',              'Completou os primeiros 3 simulados',                 '🚀', 200,  FALSE),
    ('aprovado',              'Aprovado',               'Concluiu a jornada completa da plataforma',          '🎓', 1000, FALSE),
    ('preciso_de_ajuda',      'Preciso de Ajuda',       'Errou 5 questões consecutivas',                      '😅', 0,    TRUE),
    ('genio',                 'Gênio',                  'Acertou 20 questões consecutivas',                   '🧠', 400,  FALSE),
    ('descansar_pra_que',     'Descansar pra quê?',     'Estudou nos dois dias do final de semana',           '☕', 100,  FALSE),
    ('rei_da_madrugada',      'Rei da Madrugada',       'Ficou logado por 2h durante a madrugada',            '🌙', 150,  TRUE),
    ('maratonista',           'Maratonista',            'Realizou 5 simulados em uma semana',                 '🏃', 300,  FALSE),
    ('perfeccionista',        'Perfeccionista',         'Obteve 100% em um simulado',                         '💯', 500,  FALSE),
    ('explorador',            'Explorador',             'Estudou todas as áreas do ENEM',                     '🗺️', 400,  FALSE),
    ('consistente',           'Consistente',            'Manteve streak de 7 dias',                           '🔥', 200,  FALSE),
    ('incansavel',            'Incansável',             'Respondeu mais de 1000 questões',                    '💪', 500,  FALSE);


-- =============================================================================
-- V5 — TRILHAS DE APRENDIZADO (com seeds)
-- =============================================================================

CREATE TABLE trail_nodes (
    trail_node_id SERIAL       PRIMARY KEY,
    code          VARCHAR(100) NOT NULL UNIQUE,
    label         VARCHAR(255) NOT NULL,
    position      INTEGER      NOT NULL,
    exam_type     VARCHAR(50)  NOT NULL DEFAULT 'GENERIC',
    active        BOOLEAN      NOT NULL DEFAULT TRUE
);

COMMENT ON TABLE  trail_nodes          IS 'Nodos (passos) das trilhas de aprendizado.';
COMMENT ON COLUMN trail_nodes.code     IS 'Código único do nodo, referenciado pelo frontend.';
COMMENT ON COLUMN trail_nodes.position IS 'Ordem do nodo dentro da trilha (menor = primeiro).';
COMMENT ON COLUMN trail_nodes.exam_type IS 'Tipo de prova associado: ENEM | GENERIC.';

CREATE TABLE user_trail_progress (
    user_id       UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    trail_node_id INTEGER     NOT NULL REFERENCES trail_nodes(trail_node_id) ON DELETE CASCADE,
    state         VARCHAR(20) NOT NULL DEFAULT 'LOCKED',
    started_at    TIMESTAMP WITH TIME ZONE,
    completed_at  TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (user_id, trail_node_id),
    CONSTRAINT chk_trail_state CHECK (state IN ('LOCKED', 'CURRENT', 'DONE'))
);

CREATE INDEX idx_user_trail_user_id ON user_trail_progress(user_id);

COMMENT ON TABLE  user_trail_progress       IS 'Progresso do usuário em trilhas de estudo.';
COMMENT ON COLUMN user_trail_progress.state IS 'Estado: LOCKED | CURRENT | DONE.';

INSERT INTO trail_nodes (code, label, position, exam_type) VALUES
    ('simulado_geral',     'Simulado Geral',       1, 'ENEM'),
    ('historia_humanismo', 'História e Humanismo', 2, 'ENEM'),
    ('quimica_fisica',     'Química e Física',     3, 'ENEM'),
    ('calculo_i',          'Questões Cálculo I',   4, 'ENEM'),
    ('nivel_5',            'Nível 5',              5, 'ENEM');


-- =============================================================================
-- V6 — TENTATIVAS DE SIMULADO
-- (FK exam_id → exams adicionada em V9, após a tabela exams existir)
-- =============================================================================

CREATE TABLE exam_attempts (
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID          NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    exam_id         UUID,
    exam_title      VARCHAR(255),
    status          VARCHAR(20)   NOT NULL DEFAULT 'IN_PROGRESS',
    correct_answers INTEGER       NOT NULL DEFAULT 0,
    total_questions INTEGER       NOT NULL DEFAULT 0,
    percentage      NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    started_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    finished_at     TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT chk_attempt_status CHECK (status IN ('IN_PROGRESS', 'FINISHED', 'ABANDONED'))
);

CREATE INDEX idx_exam_attempts_user_id     ON exam_attempts(user_id);
CREATE INDEX idx_exam_attempts_user_status ON exam_attempts(user_id, status);

COMMENT ON TABLE  exam_attempts             IS 'Tentativas de simulado dos usuários.';
COMMENT ON COLUMN exam_attempts.exam_id     IS 'UUID do exame. FK adicionada em V9 (SET NULL ao deletar o exame).';
COMMENT ON COLUMN exam_attempts.exam_title  IS 'Título desnormalizado para leitura rápida no dashboard sem JOIN.';
COMMENT ON COLUMN exam_attempts.status      IS 'Status: IN_PROGRESS | FINISHED | ABANDONED.';
COMMENT ON COLUMN exam_attempts.percentage  IS 'Percentual de acerto calculado ao finalizar.';


-- =============================================================================
-- V7 — PROVAS, QUESTÕES E ALTERNATIVAS
-- =============================================================================

CREATE TYPE question_type_enum AS ENUM ('single', 'multiple');
CREATE TYPE language_enum      AS ENUM ('pt_br', 'en', 'es');

CREATE TABLE exams (
    exam_id    UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_code  VARCHAR(100) NOT NULL UNIQUE,
    name       VARCHAR(255) NOT NULL,
    year       INTEGER,
    exam_type  VARCHAR(100),
    exam_day   INTEGER,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_exams_exam_code ON exams(exam_code);

COMMENT ON TABLE  exams          IS 'Provas importadas (ENEM, vestibulares, concursos, etc.).';
COMMENT ON COLUMN exams.exam_code IS 'Identificador externo da prova no JSON de origem.';
COMMENT ON COLUMN exams.exam_day  IS 'Número do dia da prova (ex: 1 = Ciências Humanas + Linguagens no ENEM).';

CREATE TABLE exam_tags (
    exam_id UUID         NOT NULL REFERENCES exams(exam_id) ON DELETE CASCADE,
    tag     VARCHAR(100) NOT NULL,
    PRIMARY KEY (exam_id, tag)
);

COMMENT ON TABLE exam_tags IS 'Tags livres associadas a cada prova (ex: linguagens, humanas).';

CREATE TABLE questions (
    question_id   UUID               PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id       UUID               NOT NULL REFERENCES exams(exam_id) ON DELETE CASCADE,
    question_code VARCHAR(100)       NOT NULL UNIQUE,
    statement     TEXT,
    option_text   VARCHAR(100),
    language      language_enum      NOT NULL DEFAULT 'pt_br',
    question_type question_type_enum NOT NULL DEFAULT 'single',
    difficulty    VARCHAR(20)        NOT NULL DEFAULT 'MEDIUM',
    subject       VARCHAR(100),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT chk_question_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD'))
);

CREATE INDEX idx_questions_exam_id ON questions(exam_id);

COMMENT ON TABLE  questions               IS 'Questões vinculadas a uma prova.';
COMMENT ON COLUMN questions.question_code IS 'Identificador externo da questão no JSON de origem.';
COMMENT ON COLUMN questions.option_text   IS 'Campo auxiliar do JSON de origem — identifica língua/disciplina (ex: ingles, espanhol).';
COMMENT ON COLUMN questions.difficulty    IS 'Dificuldade: EASY | MEDIUM | HARD. Usada na correção ENEM aproximada.';
COMMENT ON COLUMN questions.subject       IS 'Matéria/área da questão (ex: Matemática, Física, História).';

CREATE TABLE question_tags (
    question_id UUID         NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    tag         VARCHAR(100) NOT NULL,
    PRIMARY KEY (question_id, tag)
);

COMMENT ON TABLE question_tags IS 'Tags livres associadas a cada questão (ex: equação, segunda guerra).';

CREATE TABLE answers (
    answer_id   UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id UUID        NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    label       VARCHAR(10),
    statement   TEXT        NOT NULL,
    is_correct  BOOLEAN     NOT NULL DEFAULT FALSE,
    position    INTEGER     NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_answers_question_id ON answers(question_id);

COMMENT ON TABLE  answers            IS 'Alternativas de cada questão.';
COMMENT ON COLUMN answers.answer_id  IS 'UUID da alternativa.';
COMMENT ON COLUMN answers.label      IS 'Rótulo da alternativa: A | B | C | D | E. Nullable — importações via script podem omitir.';
COMMENT ON COLUMN answers.is_correct IS 'TRUE para a alternativa correta. Para "multiple": pode haver mais de uma.';
COMMENT ON COLUMN answers.position   IS 'Ordem de exibição da alternativa.';


-- =============================================================================
-- V8 — reservada (attempt_answers removida — ver V8__create_attempt_answers.sql)
-- =============================================================================


-- =============================================================================
-- V9 — FK: exam_attempts → exams
-- ON DELETE SET NULL preserva histórico mesmo se o exame for deletado.
-- =============================================================================

ALTER TABLE exam_attempts
    ADD CONSTRAINT fk_exam_attempts_exam_id
    FOREIGN KEY (exam_id) REFERENCES exams(exam_id) ON DELETE SET NULL;

COMMENT ON COLUMN exam_attempts.exam_id IS 'UUID do exame. SET NULL ao deletar o exame (histórico preservado).';
