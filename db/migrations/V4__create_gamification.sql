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

COMMENT ON TABLE user_progress IS 'Progresso do usuário: XP, nível, streak, moedas e vidas.';
COMMENT ON COLUMN user_progress.lives IS 'Vidas disponíveis para simulados gamificados.';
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

COMMENT ON TABLE user_subject_performance IS 'Desempenho por matéria para dashboards. Atualizado após cada tentativa finalizada.';
COMMENT ON COLUMN user_subject_performance.accuracy_percentage IS 'Percentual de acerto (0–100). Derivar WEAK/STRONG na camada de aplicação (< 50 = fraco).';
COMMENT ON COLUMN user_subject_performance.total_answered IS 'Total de questões respondidas nessa matéria (para calcular a média incremental).';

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

COMMENT ON TABLE achievements IS 'Conquistas (badges) disponíveis na plataforma.';
COMMENT ON COLUMN achievements.secret IS 'Conquistas secretas não aparecem na lista antes de desbloqueadas.';
COMMENT ON COLUMN achievements.icon IS 'Emoji ou código de ícone exibido no card da conquista.';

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
