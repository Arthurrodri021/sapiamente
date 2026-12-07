-- Bootstrap do admin numa base nova/temporária: a V25 (grant_admin_to_owner) já rodou como
-- no-op porque a conta do dono ainda não existia. Aqui, com a conta já criada, marcamos o
-- e-mail como verificado (para não travar o login) e reconcedemos a role ADMIN.
-- Idempotente e seguro também na base original (COALESCE preserva o verified; o NOT EXISTS
-- e a PK de user_roles evitam duplicar a associação).

UPDATE users
SET email_verified_at = COALESCE(email_verified_at, now())
WHERE email = 'primaldevsdevs@gmail.com';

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
