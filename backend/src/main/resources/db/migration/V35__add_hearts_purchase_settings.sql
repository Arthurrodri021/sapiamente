-- Compra de corações com moedas (Roleta — usuário Free).
-- Ao zerar os corações, o app oferece comprar mais com moedas em vez de só
-- redirecionar para Planos. Preços parametrizáveis pelo Admin (app_settings).
-- Pacote de 5 a 200 moedas = desconto sobre 5×50 (250) → 20%.
INSERT INTO app_settings (setting_key, setting_value, value_type, description) VALUES
    ('gamification.hearts.buy_single_cost', '50',  'INT', 'Custo em moedas para comprar 1 coração avulso'),
    ('gamification.hearts.buy_pack_cost',   '200', 'INT', 'Custo em moedas do pacote de corações'),
    ('gamification.hearts.buy_pack_size',   '5',   'INT', 'Quantidade de corações no pacote');
