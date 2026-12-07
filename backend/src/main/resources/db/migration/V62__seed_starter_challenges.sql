-- Conjunto inicial de metas/desafios (para a tela não nascer vazia). Todas ativas e sem janela
-- (start/end nulos = sempre válidas). São EDITÁVEIS/REMOVÍVEIS no admin (Negócio → Desafios).
-- Cobre os 4 goalTypes (ANSWER_QUESTIONS, CORRECT_STREAK, FINISH_SIMULADO, KEEP_STREAK) e os 2
-- escopos (DAILY, WEEKLY). Recompensas calibradas pela economia atual (roleta ~4 moedas/acerto,
-- login diário 10, simulado Free custa 150).

INSERT INTO challenges
    (challenge_id, code, title, description, scope, goal_type, goal_target, reward_xp, reward_coins, active, created_at, updated_at)
VALUES
    (gen_random_uuid(), 'DAILY_WARMUP',   'Aquecimento diário',     'Responda 10 questões hoje.',              'DAILY',  'ANSWER_QUESTIONS', 10, 30,  15, true, now(), now()),
    (gen_random_uuid(), 'DAILY_STREAK5',  'Cinco na sequência',     'Acerte 5 questões seguidas.',             'DAILY',  'CORRECT_STREAK',    5, 40,  20, true, now(), now()),
    (gen_random_uuid(), 'WEEK_MARATHON',  'Maratonista da semana',  'Responda 50 questões nesta semana.',      'WEEKLY', 'ANSWER_QUESTIONS', 50, 120, 60, true, now(), now()),
    (gen_random_uuid(), 'WEEK_SIMULADOS', 'Três simulados',         'Finalize 3 simulados nesta semana.',      'WEEKLY', 'FINISH_SIMULADO',   3, 150, 70, true, now(), now()),
    (gen_random_uuid(), 'WEEK_STREAK7',   'Semana cheia',           'Mantenha 7 dias de ofensiva.',            'WEEKLY', 'KEEP_STREAK',       7, 200, 100, true, now(), now());
