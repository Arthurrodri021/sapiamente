-- Contadores de sequência por sessão de roleta (para conquistas Gênio = 20 acertos
-- consecutivos e Preciso de Ajuda = 5 erros consecutivos). Diferente de `consecutivos`,
-- que zera ao subir de dificuldade, estes contam a sequência crua dentro da sessão.
ALTER TABLE roleta_sessions ADD COLUMN correct_streak INTEGER NOT NULL DEFAULT 0;
ALTER TABLE roleta_sessions ADD COLUMN wrong_streak   INTEGER NOT NULL DEFAULT 0;
