# Handoff — Filtros da Roleta + Área do Administrador

> Documento de implementação para o sistema desktop (Answer).
> Protótipo de referência: `Answer Admin.html` e `Answer Redesign.html` (aba **Roleta**).
> Stack do protótipo: React 18 + CSS com design tokens. Adapte os componentes ao seu framework
> (React/Vue/Electron) — o que importa aqui é **layout, estados, contratos de dados e regras**.

---

## 0. Índice
1. [Tokens de design (base obrigatória)](#1-tokens-de-design)
2. [Entrega A — Filtros na Roleta de Questões](#2-entrega-a--filtros-na-roleta)
3. [Entrega B — Área do Administrador](#3-entrega-b--área-do-administrador)
4. [Integração de observabilidade (Grafana + Prometheus + Loki)](#4-observabilidade)
5. [Contratos de API sugeridos](#5-contratos-de-api)
6. [Mapa de arquivos do protótipo](#6-mapa-de-arquivos)
7. [Checklist de implementação](#7-checklist)

---

## 1. Tokens de design

Todo o visual depende destas variáveis CSS (já existem em `answer-redesign.css` → `:root`).
A folha do admin (`answer-admin.css`) **reusa** estes tokens — não redefina cores.

```css
/* Cores de marca */
--ink:#062421;  --ink-2:#0A332E;
--teal:#0FB7A6; --teal-deep:#0A8C7E; --teal-ink:#063A35;
--lime:#B7F23D; --lime-deep:#8AD019;
--coral:#FF6B5E; --coral-deep:#E24B3E;
--gold:#FFC53D; --gold-deep:#E0A013;
--violet:#8B7CF6;

/* Superfícies / texto / linhas */
--surface:#FFFFFF; --surface-2:#F5F8F4;
--text:#0B201C; --text-mid:#4C615B; --text-dim:#8A9C95;
--line:rgba(6,35,31,0.09); --line-2:rgba(6,35,31,0.14);

/* Raios e sombras */
--r-lg:30px; --r-md:20px; --r-sm:14px;
--sh-soft:0 2px 8px rgba(6,40,35,.06),0 12px 30px rgba(6,40,35,.07);
--sh-card:0 4px 14px rgba(6,40,35,.08),0 24px 50px rgba(6,40,35,.10);
--sh-pop:0 30px 70px rgba(4,28,25,.30);

/* Tipografia */
--font:'Plus Jakarta Sans', system-ui, sans-serif;   /* corpo */
--display:'Space Grotesk', var(--font);               /* títulos/números */
```

**Regras de uso**
- Números, KPIs, títulos → `font-family: var(--display)`, `font-weight:700`.
- Verde-teal = ação/primário; lime = sucesso/destaque positivo; coral = erro/perigo; gold = atenção/pendente.
- Cards: `background:var(--surface)`, `border:1px solid var(--line)`, `border-radius:var(--r-md)`, `box-shadow:var(--sh-soft)`.

---

## 2. Entrega A — Filtros na Roleta

### 2.1 O que muda
Na tela de **seleção** da Roleta, acima do grid de trilhas, entra uma **barra de filtros** com dois grupos:

| Filtro | Opções | Efeito |
|---|---|---|
| **Prova** | Todas · ENEM · Fuvest · Unicamp · UERJ | Mostra apenas as **disciplinas (cards)** que pertencem àquela prova. Os cards continuam separados por matéria. |
| **Dificuldade** | Todas · Fácil · Média · Difícil | `Todas` = modo adaptativo original (escala conforme acertos). Um nível fixo = **modo treino**: todas as questões saem sempre naquele nível. |

Um contador à direita mostra `N trilhas · <prova>`.

### 2.2 Modelo de dados

```js
// Cada prova expõe um subconjunto de disciplinas. subjects:null = todas.
const PROVAS = [
  { id:'todas',   name:'Todas',   subjects:null },
  { id:'enem',    name:'ENEM',    subjects:['Matematica','Fisica','Quimica','Historia','Biologia','Linguagens'] },
  { id:'fuvest',  name:'Fuvest',  subjects:['Matematica','Fisica','Quimica','Historia'] },
  { id:'unicamp', name:'Unicamp', subjects:['Matematica','Fisica','Historia','Linguagens'] },
  { id:'uerj',    name:'UERJ',    subjects:['Quimica','Biologia','Historia'] },
];
const DIFFS = ['todas','Fácil','Média','Difícil'];
```

> ⚠️ No sistema real, **substitua os arrays estáticos** por uma chamada que retorne, para cada prova,
> as disciplinas que de fato têm questões cadastradas (ver §5 — `GET /api/roleta/provas`).

### 2.3 Filtragem dos cards

```js
const provaObj = PROVAS.find(p => p.id === prova);
const visiveis = TRILHAS.filter(t => !provaObj.subjects || provaObj.subjects.includes(t.id));
```

### 2.4 Regra da dificuldade fixa (modo treino)

A partida (`Play`) recebe um parâmetro `fixedDiff`:
- `dificuldade === 'todas'` → `fixedDiff = null` → mantém o motor adaptativo (sobe o nível a cada N acertos).
- nível selecionado → `fixedDiff = índice do nível (0/1/2)` → **trava** o nível: não escala e sempre puxa a próxima questão daquele nível.

Pontos onde `fixedDiff` precisa ser respeitado no motor de partida:
1. **questão inicial** → `firstByDiff(bank, used, fixedDiff ?? 0)`
2. **escalonamento por acerto** → só executa `if (fixedDiff == null && ...)`.
3. **avanço de questão** → `firstByDiff(bank, used, fixedDiff ?? diffAtual)`.

O texto do subtítulo também muda: em modo treino, informe “as questões virão sempre no nível X”.

### 2.5 CSS pronto (classe `.roleta-filters`)
Já está em `answer-redesign.css`. Estrutura: `.roleta-filters > .rf-group (label + .rf-pills > .rf-pill) + .rf-divider + .rf-count`.
Pills de dificuldade ativas usam cores semânticas: `.easy`→lime, `.med`→gold, `.hard`→gradiente coral.

---

## 3. Área do Administrador

App **separado** do app do aluno (rota/janela própria, ex.: `/admin`). Reusa os mesmos tokens.

### 3.1 Layout (shell)
```
┌──────────┬───────────────────────────────────────────┐
│ SIDEBAR  │ TOPBAR  (breadcrumb + título | busca | env)│
│ (escura) ├───────────────────────────────────────────┤
│ nav por  │ CONTEÚDO da página ativa                   │
│ seções   │                                            │
│ + perfil │                                            │
└──────────┴───────────────────────────────────────────┘
```
- Sidebar: `250px`, `background:var(--ink)`, sticky full-height. Item ativo: barra lime à esquerda.
- Topbar: sticky, `backdrop-filter:blur`, chip “Produção” com dot pulsante.
- Toast global de confirmação (`.adm-toast`), 2,4 s, aparece em ações de salvar.
- Página ativa persistida em `localStorage('answer-admin-page')`.

### 3.2 Navegação (seções → itens)

| Seção | Item | id | Conteúdo |
|---|---|---|---|
| Geral | Visão geral | `dashboard` | Observabilidade (§4) |
| Conteúdo | Inserir provas | `provas` | Upload PDF/JSON + imagens + metadados |
| Conteúdo | Questões reportadas | `conteudo` | Moderação (badge com contagem) |
| Negócio | Planos & preços | `planos` | Editar custos dos planos + pacotes de moedas |
| Negócio | Usuários | `usuarios` | Lista com filtros + alterar plano |
| Negócio | Cupons | `cupons` | Criar/listar cupons |
| Sistema | Configurações | `config` | Economia/gamificação + feature flags + broadcast |

### 3.3 Inserir provas (`provas`)
- **Dropzone 1**: arquivo de questões — aceita `.pdf` ou `.json` (até 20 MB). Lista os arquivos enviados como chips com tipo/tamanho/remover.
- Toggle **“Importar gabarito automaticamente”**.
- **Dropzone 2**: imagens das questões (PNG/JPG, várias). Vinculadas à questão pelo identificador (ex.: `Q3`) presente no arquivo.
- **Dados da prova**: nome, banca/tipo, ano, duração, disciplina, nº de questões, visibilidade (publicar/rascunho/agendar).
- **Pré-visualização**: lista das questões detectadas (número, disciplina, dificuldade, enunciado, thumb de imagem se houver).
- Ações: **Publicar prova** / **Salvar rascunho**. Tabela de **uploads recentes** abaixo.

**Parsing esperado do JSON** (sugestão de schema de importação):
```json
{
  "prova": { "nome":"ENEM 2024 · 2º dia", "banca":"ENEM", "ano":2024, "duracao":"5h30" },
  "questoes": [
    { "numero":3, "disciplina":"Física", "dificuldade":"Difícil",
      "enunciado":"…", "imagem":"Q3", "alternativas":["…"], "correta":2 }
  ]
}
```

### 3.4 Planos & preços (`planos`)
- 3 cards de plano (Gratuito / Pro Mensal / Pro Anual). Cada um: nome, **preço editável** (input), período, lista de features, toggle ativo/inativo, botão Salvar.
- Tabela de **pacotes de moedas** (loja in-app) com preço editável por linha.

### 3.5 Usuários (`usuarios`)
- **Filtros**: busca por nome/e-mail, status (ativo/pendente/inativo/cancelado), plano, **intervalo de data de pagamento** (de / até). Botão limpar.
- **Tabela**: avatar+nome+email, plano (tag), status (tag), último pagamento, valor, ação **Alterar plano**.
- **Modal “Alterar plano”**: mostra plano atual, seletor do novo plano, campo **motivo** (auditoria), aplicar/cancelar. Ao aplicar → atualiza linha + toast.
  - ⚠️ A alteração é **manual** e **não** dispara cobrança. Registrar no log de auditoria (quem, quando, de→para, motivo).

Estrutura de usuário:
```js
{ id, name, email, plan:'free'|'pro'|'anual', status:'ativo'|'pendente'|'inativo'|'cancelado',
  pay:'YYYY-MM-DD'|'—', value:'R$ 19,90' }
```
Lógica de filtro de data: `from`/`to` comparam string `YYYY-MM-DD`; usuários sem pagamento (`'—'`) são excluídos quando há filtro de data ativo.

### 3.6 Configurações (`config`)
- **Economia & gamificação** (inputs): XP por acerto, moedas por questão, vidas máximas, regeneração de vida (min), custo de recarga (moedas), bônus de ofensiva.
- **Feature flags** (toggles): Roleta, novo motor de simulado (beta), loja, **modo manutenção** (bloqueia alunos).
- **Broadcast**: textarea + enviar comunicado a todos os alunos.

### 3.7 Questões reportadas (`conteudo`) e Cupons (`cupons`)
- Reportadas: lista com nº de reports, enunciado, disciplina, motivo mais citado; ações Revisar / Remover. Badge na sidebar = total pendente.
- Cupons: formulário (código, desconto, limite de usos, validade) + tabela com status e remover.

---

## 4. Observabilidade

O dashboard (`dashboard`) é a **camada de visualização**. No protótipo os gráficos usam dados mock;
no sistema real eles devem consumir as ferramentas abaixo. Recomendação: **embutir painéis do Grafana**
(que já agrega Prometheus + Loki) ou consumir as APIs diretamente.

### 4.1 Fontes
| Fonte | Papel | Como consumir |
|---|---|---|
| **Prometheus** | métricas (req/min, taxa de erro, latência p95, status 2xx/4xx/5xx, saúde) | API `GET /api/v1/query` e `/query_range` (PromQL) |
| **Loki** | logs em tempo real | `GET /loki/api/v1/query_range` ou stream via `tail` (WebSocket) |
| **Grafana** | dashboards prontos | **iframe** de painel (`/d-solo/...&panelId=N`) ou Grafana JSON API |

### 4.2 Mapeamento painel → query (exemplos PromQL)
- **Req/min**: `sum(rate(http_requests_total[1m])) * 60`
- **Taxa de erro**: `sum(rate(http_requests_total{status=~"5.."}[5m])) / sum(rate(http_requests_total[5m]))`
- **Latência p95**: `histogram_quantile(0.95, sum(rate(http_request_duration_seconds_bucket[5m])) by (le))`
- **DAU**: métrica de negócio exportada (ex.: `answer_active_users`).
- **Status donut**: `sum by (class) (rate(http_requests_total[5m]))` agrupado em 2xx/4xx/5xx.

### 4.3 Loki — stream de logs
No protótipo, `LokiStream` simula novas linhas a cada ~2 s. No real:
- Consultar `query_range` (LogQL, ex.: `{app="answer-api"}`) para histórico inicial e abrir `tail` para o live.
- Formato exibido por linha: `timestamp` · `nível` (INFO/WARN/ERROR/DEBUG, com cor) · `mensagem`.
- Estilo já pronto na classe `.loki` (terminal escuro, mono).

### 4.4 Recomendação de arquitetura
Mais simples e robusto: **incorporar painéis Grafana via iframe** nos slots dos gráficos
(passando `&from`/`&to`/`&theme=light`) e usar a API do Loki só para o stream ao vivo.
Evita reimplementar agregação no front. Os componentes `AreaChart/BarChart/Donut/Sparkline`
do protótipo servem de fallback/placeholder até os painéis Grafana entrarem.

---

## 5. Contratos de API

> Sugestões — ajuste aos seus padrões. Todos sob auth de admin (RBAC).

```
# Roleta
GET  /api/roleta/provas
     → [{ id, name, subjects:[disciplinaId] }]   # só disciplinas com questões
GET  /api/roleta/sessao?prova=fuvest&trilha=fisica&dificuldade=Média
     → { questoes:[…], adaptativo:false }          # dificuldade omitida/"todas" => adaptativo:true

# Provas (admin)
POST /api/admin/provas            (multipart: arquivo pdf|json + imagens[])
     → { provaId, questoesDetectadas, avisos:[] }
GET  /api/admin/provas?status=…   → lista uploads
PATCH/api/admin/provas/:id        → publicar / rascunho / agendar

# Planos
GET   /api/admin/planos
PATCH /api/admin/planos/:id       { price, active, feats }
PATCH /api/admin/pacotes-moedas/:id { price }

# Usuários
GET   /api/admin/usuarios?q=&status=&plan=&payFrom=&payTo=&page=
      → { items:[…], total }
PATCH /api/admin/usuarios/:id/plano  { plano, motivo }   # registra auditoria
GET   /api/admin/usuarios/:id/auditoria

# Conteúdo / Cupons / Config
GET   /api/admin/reportes
POST  /api/admin/reportes/:id/resolver  { acao:'revisar'|'remover' }
GET   /api/admin/cupons   ·  POST /api/admin/cupons   ·  DELETE /api/admin/cupons/:code
GET   /api/admin/config   ·  PATCH /api/admin/config   { economia, flags }
POST  /api/admin/broadcast { mensagem }

# Observabilidade (proxy server-side; nunca exponha Prometheus/Loki direto ao browser)
GET   /api/admin/metrics?query=<promql>&range=
GET   /api/admin/logs?query=<logql>&tail=true   (SSE/WebSocket)
```

---

## 6. Mapa de arquivos do protótipo

| Arquivo | Conteúdo | Reaproveitável? |
|---|---|---|
| `answer-redesign.css` | tokens + estilos do app do aluno + `.roleta-filters` | **Sim** — base de tokens |
| `answer-admin.css` | todo o CSS do admin (layout, tabelas, filtros, upload, modal, charts) | **Sim** |
| `admin-core.jsx` | ícones SVG, componentes de gráfico (Area/Bar/Donut/Sparkline), dados mock | charts/ícones sim; dados = trocar por API |
| `admin-dashboard.jsx` | página de observabilidade + `LokiStream` | estrutura sim; ligar às fontes |
| `admin-provas.jsx` | upload de provas | sim |
| `admin-users-plans.jsx` | planos + usuários + modal alterar plano | sim |
| `admin-misc.jsx` | reportadas + cupons + config | sim |
| `admin-app.jsx` | shell (sidebar/topbar/rotas/toast) | sim |
| `ad2-roleta.jsx` | Roleta com filtros (`Select2`, `Play2`, `RoletaFlow`) | referência da lógica |

> Os ícones são SVG line desenhados à mão em `ICONS` (`admin-core.jsx`). Pode trocar por sua
> biblioteca de ícones mantendo `stroke:currentColor; fill:none; stroke-width:~2`.

---

## 7. Checklist

**Roleta**
- [ ] Endpoint que retorna provas + disciplinas com questões.
- [ ] Barra de filtros (prova + dificuldade) + contador.
- [ ] Filtrar cards por `subjects` da prova.
- [ ] Passar `fixedDiff` à partida; travar escalonamento em modo treino.
- [ ] Subtítulo dinâmico (adaptativo × treino).

**Admin**
- [ ] Shell: sidebar + topbar + rota persistida + RBAC.
- [ ] Dashboard ligado a Prometheus/Loki/Grafana (iframe ou proxy).
- [ ] Upload de provas (PDF/JSON + imagens) com parsing e preview.
- [ ] Planos: preços editáveis + pacotes de moedas.
- [ ] Usuários: filtros (incl. data de pagamento) + modal alterar plano + auditoria.
- [ ] Config: economia + feature flags + broadcast.
- [ ] Reportadas + cupons.
- [ ] Toast de confirmação nas ações de escrita.

**Segurança**
- [ ] Todas as rotas `/api/admin/*` exigem papel admin.
- [ ] Prometheus/Loki nunca expostos diretamente ao browser — sempre via proxy server-side.
- [ ] Log de auditoria para: alterar plano, publicar prova, mudar preço, feature flags, broadcast.
```
