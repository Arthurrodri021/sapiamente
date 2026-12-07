-- Pacotes de moedas vendidos na Loja (tela de Planos). Editáveis pelo admin no futuro.
-- coins = base; bonus = extra; total creditado = coins + bonus.
CREATE TABLE coin_packages (
    package_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code       VARCHAR(40) UNIQUE NOT NULL,
    name       VARCHAR(80) NOT NULL,
    coins      INTEGER NOT NULL,
    bonus      INTEGER NOT NULL DEFAULT 0,
    price      NUMERIC(10,2) NOT NULL,
    active     BOOLEAN NOT NULL DEFAULT TRUE,
    position   INTEGER NOT NULL DEFAULT 0
);

COMMENT ON TABLE coin_packages IS 'Pacotes de moedas da Loja; total creditado = coins + bonus.';

-- Seeds (pacotes do protótipo da tela de Planos)
INSERT INTO coin_packages (code, name, coins, bonus, price, position) VALUES
    ('pack-s', 'Punhado de moedas', 100,  0,   4.90,  0),
    ('pack-m', 'Pacote popular',    500,  50,  19.90, 1),
    ('pack-l', 'Pacote turbo',      1000, 200, 39.90, 2);
