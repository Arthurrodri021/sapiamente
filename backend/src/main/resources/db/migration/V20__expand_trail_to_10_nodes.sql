-- Trilha de progresso passa de 5 para 10 níveis (Handoff Início / pedido 2026-06-12).
-- Usuários existentes: novos nós nascem sem linha em user_trail_progress => LOCKED.

-- O nó 5 tinha rótulo provisório "Nível 5" — ganha um nome real.
UPDATE trail_nodes SET label = 'Linguagens e Códigos' WHERE code = 'nivel_5' AND label = 'Nível 5';

INSERT INTO trail_nodes (code, label, position, exam_type) VALUES
    ('biologia_ecologia',     'Biologia e Ecologia',      6,  'ENEM'),
    ('geografia_atualidades', 'Geografia e Atualidades',  7,  'ENEM'),
    ('matematica_avancada',   'Matemática Avançada',      8,  'ENEM'),
    ('literatura_artes',      'Literatura e Artes',       9,  'ENEM'),
    ('revisao_final',         'Revisão Final',            10, 'ENEM')
ON CONFLICT (code) DO NOTHING;
