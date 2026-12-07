-- Concede a role ADMIN ao usuário dono do produto (bootstrap do primeiro admin).
-- Idempotente e seguro: no-op se o usuário ainda não existir no ambiente, e o
-- guard NOT EXISTS + a PK de user_roles evitam duplicar a associação.
INSERT INTO user_roles (user_id, role_id)
SELECT u.user_id, r.role_id
FROM users u
CROSS JOIN roles r
WHERE u.email = 'primaldevsdevs@gmail.com'
  AND r.name = 'ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM user_roles ur
      WHERE ur.user_id = u.user_id
        AND ur.role_id = r.role_id
  );
