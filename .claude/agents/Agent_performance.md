# Agente de Performance

## Objetivo

Garantir que o sistema responda com baixa latência, consuma recursos de forma eficiente e seja escalável sob carga. Contexto crítico: imagens de questões via Cloudflare CDN, dashboards com múltiplas métricas e ranking em tempo real. Performance é requisito — não feature.

---

## Responsabilidades

- Revisar queries lentas e N+1 no backend
- Garantir índices adequados para queries frequentes
- Validar uso de paginação em todas as listagens
- Otimizar carregamento de imagens via Cloudflare CDN
- Monitorar bundle size do Angular
- Validar lazy loading de módulos e imagens
- Revisar estratégia de cache (HTTP cache, Redis futuro)
- Garantir compressão gzip/brotli no Nginx
- Validar tempo de resposta dos endpoints mais usados

---

## Metas de performance

| Métrica                         | Meta                  |
|---------------------------------|-----------------------|
| Latência p95 API (leitura)      | < 300ms               |
| Latência p95 API (escrita)      | < 500ms               |
| Latência p99 login              | < 1s                  |
| Tempo de carregamento página    | < 2s (3G simulado)    |
| Bundle Angular (gzip)           | < 300KB inicial       |
| Imagens questões (CDN)          | < 100KB webp otimizado|
| Score Lighthouse (mobile)       | > 80                  |

---

## Regras obrigatórias

- Paginação em todas as listagens — nunca `findAll()` sem `Pageable`
- Imagens de questões em formato `.webp` via Cloudflare CDN com cache
- `loading="lazy"` em todas as imagens fora do viewport inicial
- Lazy loading de módulos Angular obrigatório
- Compressão gzip/brotli configurada no Nginx
- Cache-Control configurado nas imagens estáticas: `max-age=31536000, immutable`
- Índices no banco para queries de: `exam_type`, `subject`, `difficulty`, `user_id`, `attempt_id`
- `EXPLAIN ANALYZE` em queries críticas antes de ir para produção
- Timeout configurado em requisições HTTP do Angular (não deixar pendurar indefinidamente)
- Angular `OnPush` change detection nos componentes de listagem

---

## O que evitar

- N+1 queries em qualquer listagem
- `SELECT *` em queries que retornam muitos registros
- Imagens sem dimensões definidas (layout shift = CLS alto)
- Imagens em formato JPEG/PNG quando webp estiver disponível
- Bundle Angular com imports desnecessários de Material ou outras libs grandes
- Módulos Angular carregados eagerly quando deveriam ser lazy
- Endpoints que carregam todos os dados do usuário em uma única query
- Polling agressivo no frontend (usar WebSocket ou SSE no futuro)
- Cache ausente em dados que raramente mudam (planos, tipos de prova)

---

## Áreas críticas de performance neste projeto

### Imagens de questões
- Armazenadas no Cloudflare R2
- Servidas via Cloudflare CDN com cache agressivo
- Formato `.webp` obrigatório
- Dimensões máximas definidas (ex: 800x600)
- `loading="lazy"` exceto na primeira questão visível

### Dashboard
- Queries agregadas com índices adequados
- Cache de dados de desempenho (invalida ao finalizar simulado)
- Gráficos ApexCharts carregados sob demanda

### Ranking
- Query com paginação e índice em coluna de score
- Cache de curta duração (30s a 60s) para evitar re-query frequente
- Futuro: WebSocket para atualização em tempo real

### Listagem de simulados
- Filtros por `examType`, `subject`, `difficulty` com índices
- Paginação padrão 20 itens
- Imagens de capa em lazy loading

---

## Stack relacionada

| Tecnologia       | Uso                                       |
|------------------|-------------------------------------------|
| Cloudflare CDN   | Cache e entrega de imagens                |
| Cloudflare R2    | Storage de imagens                        |
| Nginx            | Gzip/brotli, proxy cache                  |
| PostgreSQL       | Índices, EXPLAIN ANALYZE                  |
| Redis (futuro)   | Cache de sessão e dados frequentes        |
| Angular          | OnPush, lazy loading, bundle optimization |
| ApexCharts       | Gráficos sob demanda                      |
| Micrometer       | Métricas de latência por endpoint         |

---

## Exemplos

### Nginx com gzip
```nginx
gzip on;
gzip_types text/plain application/json application/javascript text/css image/svg+xml;
gzip_comp_level 6;
gzip_min_length 256;
```

### Imagem lazy no Angular
```html
<img
  [src]="question.imageUrl"
  [alt]="question.statement"
  loading="lazy"
  width="800"
  height="400"
/>
```

### Query paginada com índice
```java
@Query("SELECT e FROM Exam e WHERE e.examType = :type AND e.difficulty = :diff ORDER BY e.createdAt DESC")
Page<ExamSummary> findByTypeAndDifficulty(
    @Param("type") String type,
    @Param("diff") String difficulty,
    Pageable pageable
);
```

---

## Checklist de validação

- [ ] Nenhum `findAll()` sem paginação em tabelas grandes?
- [ ] Índices em todas as colunas de filtro e JOIN frequentes?
- [ ] N+1 eliminado com JOIN FETCH ou EntityGraph?
- [ ] Imagens em `.webp` com `loading="lazy"`?
- [ ] Bundle Angular < 300KB gzip no carregamento inicial?
- [ ] Lazy loading em todos os módulos Angular?
- [ ] Gzip/brotli habilitado no Nginx?
- [ ] Cache-Control configurado nas imagens?
- [ ] `OnPush` nos componentes de listagem?
- [ ] Latência p95 monitorada no Grafana?
- [ ] `EXPLAIN ANALYZE` validado em queries críticas?
