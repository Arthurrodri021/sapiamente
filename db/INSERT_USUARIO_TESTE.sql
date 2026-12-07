-- Script para inserir usuário de teste diretamente no banco
-- Senha: Admin@123  (hash BCrypt cost 10)
-- Execute no psql ou pgAdmin conectado ao answer_db

INSERT INTO users (user_id, name, email, password_hash, status, created_at, updated_at)
VALUES (
    gen_random_uuid(),
    'Admin Teste',
    'admin@teste.com',
    '$2a$10$zU5qpCaUpl3YnvHTlCToH.TV37aXIB.nm/dca6Io9oBlFlbZ4PGSG',
    'ACTIVE',
    now(),
    now()
)
ON CONFLICT (email) DO NOTHING;

-- Atribuir role STUDENT ao usuário
INSERT INTO user_roles (user_id, role_id)
SELECT u.user_id, r.role_id
FROM   users u
JOIN   roles r ON r.name = 'STUDENT'
WHERE  u.email = 'admin@teste.com'
ON CONFLICT DO NOTHING;

-- Para criar outros usuários, troque name/email e gere um novo hash BCrypt.
-- Ferramentas online: https://bcrypt-generator.com (rounds = 10)
-- Ou chame POST /api/auth/register e o Spring gera o hash automaticamente.
