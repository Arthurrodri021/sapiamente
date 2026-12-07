-- País do cliente (ISO alpha-2, ex.: 'BR') em cada evento de uso, vindo do cabeçalho CF-IPCountry da
-- Cloudflare. Só o país, nunca o IP. NULL = desconhecido (eventos antigos, dev local, Tor).
ALTER TABLE analytics_events ADD COLUMN country VARCHAR(2);

CREATE INDEX idx_analytics_events_country_created ON analytics_events(country, created_at);
