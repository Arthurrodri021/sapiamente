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

COMMENT ON TABLE users IS 'Usuários cadastrados na plataforma.';
COMMENT ON COLUMN users.user_id IS 'UUID primário do usuário.';
COMMENT ON COLUMN users.email IS 'Email único do usuário.';
COMMENT ON COLUMN users.password_hash IS 'Hash BCrypt da senha.';
COMMENT ON COLUMN users.email_verified_at IS 'Quando o email foi verificado. NULL = não verificado.';
COMMENT ON COLUMN users.status IS 'Status: ACTIVE | INACTIVE.';

CREATE TABLE roles (
    role_id SERIAL      PRIMARY KEY,
    name    VARCHAR(50) NOT NULL UNIQUE
);

COMMENT ON TABLE roles IS 'Papéis disponíveis no sistema.';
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
