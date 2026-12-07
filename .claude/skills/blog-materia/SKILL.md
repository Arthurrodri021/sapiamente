---
description: Transforma uma notícia ou texto da internet numa matéria do Blog da Sapiamente, no padrão visual e editorial das matérias existentes, verificando as informações em fontes oficiais. Gera o arquivo .md com front matter em docs/blog/posts/ (para importar em Admin → Conteúdo → Blog → Importar .md) e a capa PNG (1600×900). Ativa quando o usuário pedir para criar, adaptar, formatar ou transformar uma notícia/texto/link em matéria, post ou artigo do blog.
triggers:
  - "matéria do blog"
  - "materia do blog"
  - "post do blog"
  - "artigo do blog"
  - "notícia para o blog"
  - "noticia para o blog"
  - "transforme em matéria"
  - "adeque ao blog"
---

# Skill: Matéria do Blog

## O que faz

Recebe uma notícia (link, texto colado ou PDF) e entrega **uma matéria pronta para importar**:

1. `docs/blog/posts/<slug>.md` — front matter + corpo em Markdown, no padrão do blog.
2. `frontend/src/assets/blog/<slug>.png` — capa 1600×900 no padrão visual das outras.
   **Formato obrigatório da capa: JPEG, PNG ou WebP · máx. 5 MB · ideal 1600×900** (é o que o
   upload de capa do admin aceita). Nunca entregue a capa só em SVG.

O usuário importa o `.md` em **Admin → Conteúdo → Blog → Importar .md** (o editor é preenchido; ele confere e salva). Também dá para publicar por script: `node scripts/blog/importar-posts.mjs --only <slug>`.

**Referência obrigatória antes de escrever:** leia pelo menos um artigo existente em
`docs/blog/posts/` (o `metodos-de-estudo-enem-vestibulares.md` é o padrão de tom e estrutura;
os guias `guia-*.md` são o padrão para provas e calendários). A matéria nova deve parecer escrita
pela mesma pessoa.

---

## Passo 1 — Ler a fonte

- **Link:** use WebFetch. Se o site bloquear (403), busque o mesmo conteúdo por WebSearch.
- **Texto colado:** trate como material bruto — pode ter erros, datas velhas e trechos de PDF quebrados
  (cabeçalhos "Página 1 de 2", seções vazias como "Passo a passo:" sem conteúdo). Limpe tudo isso.
- Identifique: o assunto, o público (ENEM, vestibular, concurso, estudo em geral), os fatos
  verificáveis (datas, valores, números, regras) e o que é opinião.

## Passo 2 — Verificar e completar (nunca inventar)

Todo fato objetivo precisa estar confirmado. Ordem de confiança:

1. **Fonte oficial** — edital, site do órgão (gov.br/inep, fuvest.br, vestibulinho.etec.sp.gov.br, comvest.unicamp.br, sites de bancas de concurso, Diário Oficial).
2. **Imprensa e portais educacionais** que citam a fonte oficial — use **duas fontes que concordem**.

Regras:
- **Não invente** número, data, valor, nome ou estatística. Se não encontrou fonte, **remova** o dado
  ou escreva de forma qualitativa ("a maior parte", "nas primeiras horas").
- Fontes que divergem: use a oficial; sem oficial, use a informação mais conservadora e diga que
  pode mudar ("confirme no site oficial").
- **Prazos que já passaram** (hoje é a data do contexto da sessão): reescreva no passado
  ("as inscrições aconteceram entre…") — nunca chame o leitor para um prazo vencido.
- **Complete** o texto com o que falta e é útil: horários, estrutura da prova, requisitos,
  resultado, o que levar no dia, lista de obras — sempre verificado.
- Guarde a lista de URLs usadas: ela vai na sua resposta ao usuário (não no artigo).

## Passo 3 — Definir os metadados

| Campo | Regra |
|---|---|
| `title` | Até 200 caracteres. Padrão para provas: `"Guia completo da <Prova> <Ano>: <assuntos>"`. Use aspas se tiver `:`. |
| `slug` | Minúsculas, números e hífens, sem acento (ex.: `guia-unicamp-2027`). Não pode repetir um existente em `docs/blog/posts/`. |
| `category` | Uma de: `enem`, `vestibulares`, `concursos`, `dicas`, `novidades`, `plataforma`. Vestibulinho e vestibular de universidade = `vestibulares`; tutorial/funcionamento da própria Sapiamente = `plataforma`. |
| `excerpt` | 1–2 frases, até 500 caracteres. Comece pelo fato mais importante (data, prazo, novidade). |
| `tags` | 3 a 6, minúsculas, separadas por vírgula. |
| `author` | `Equipe Sapiamente` (salvo pedido do usuário). |
| `cover` | `/assets/blog/<slug>.png` (gerada no Passo 5). |
| `publishedAt` | Data/hora atual em ISO UTC (`2026-10-27T15:00:00Z`). O blog lista do mais recente para o mais antigo. |
| `seoTitle` | Até 200 caracteres (ideal ≤ 65): palavra-chave + ano + o que o leitor encontra. |
| `seoDescription` | Até 320 caracteres (ideal 140–160): resumo com as datas/informações principais. |

## Passo 4 — Escrever no padrão do blog

### Estrutura (nesta ordem)

1. **Abertura** — 1 ou 2 parágrafos sem título: o que é, por que importa, o que o guia traz.
2. **Caixa de resumo** — `> [!RESUMO] <título>` com 3 a 5 itens em **negrito** (o essencial em 30 segundos).
3. **Seções numeradas com `##`** — `## 1. Calendário oficial`, `## 2. …`. Sub-tópicos com `###`.
   A partir de 2 seções `##`, o artigo ganha o sumário "Neste artigo" automaticamente.
4. **Fechamento** — dicas práticas / próximos passos, um link interno e, quando couber, a chamada da Sapiamente.
5. **Rodapé de verificação** (para notícias com datas/regras) — depois de uma linha `---`:
   `*Informações conferidas em <dia> de <mês> de <ano> com base em <fonte>. Datas e regras podem mudar: confirme sempre no site oficial <domínio>.*`

### Blocos visuais disponíveis (use — é o que deixa a matéria bonita)

**Cronograma** (um cartão por evento — use para QUALQUER sequência de datas):

```datas
INSCRIÇÕES | 02/09 a 03/11/2026 | Somente pelo site oficial. Taxa de R$ 50.
PROVA | 06/12/2026 | Às 13h30 em todo o estado.
```

Formato: `RÓTULO EM MAIÚSCULAS | data | descrição curta`. Datas no formato `dd/mm/aaaa`, ou por extenso quando forem poucas.

**Caixas de destaque** (citação com marcador na 1ª linha; o texto depois do marcador vira o título):

```
> [!RESUMO] O essencial em 30 segundos
> - **Prova:** 6 de dezembro.

> [!DICA] Dica de ouro
> Texto curto e acionável.

> [!ATENCAO] Benefício não é inscrição
> Alertas, prazos, eliminação, golpes.

> [!INFO] Saiba mais
> Contexto complementar.
```

Use 3 a 6 caixas por matéria: nunca duas seguidas e nunca mais de uma por seção.

**Tabelas** — para comparar (critérios × benefício, dia × áreas, obra × autor, método × uso):

```
| Coluna | Coluna |
|---|---|
| **primeira coluna fica em negrito automaticamente** | texto |
```

**Passos** — lista numerada (`1.`) vira passos com círculo numerado. Use para "como fazer".

**Gráfico de barras** — só com dados reais e com fonte (valores 0–100):

```barras
titulo: Pergunta que o gráfico responde
1 dia | 34
6 dias | 25
fonte: Autor, obra e ano.
```

**Fórmulas** — `|math|\frac{1}{2}|/math|` (LaTeX). **Nunca use `$` ou `$$`.**

**Links internos** — caminhos relativos: `[texto](/blog/<slug>)`, `[simulados](/simulados)`.

### Chamada da Sapiamente (só o que existe de verdade)

Feche com uma `> [!DICA]` ligando o tema a um recurso real — nunca prometa recurso inexistente:

| Recurso | Link | Quando usar |
|---|---|---|
| Simulados com nota TRI na hora (ENEM) | `/simulados` | ENEM, provas, treino de tempo |
| Trilha de questões (dificuldade adaptativa) | `/trilha` | prática diária, vestibulares |
| Revisar meus erros (repetição espaçada) | `/revisar` | memória, revisão, erros |

Não cite provas, bancas ou conteúdos que a plataforma não tem (ex.: não diga que há questões da Etec).

### Tom e texto

- Português do Brasil, direto, acolhedor, sem exagero ("incrível", "imperdível"). Fale com "você".
- Parágrafos curtos (2–4 linhas). Negrito só no que o leitor precisa achar batendo o olho (datas, valores, regras).
- Títulos de seção informativos ("Isenção e redução da taxa"), não genéricos ("Informações").
- Valores: `R$ 228`, `R$ 2.431,50`. Horas: `13h30`. Datas: `6 de dezembro de 2026` ou `06/12/2026`.
- **Não copie** a notícia original: reescreva com suas palavras, reorganize e complete.
- Nada de HTML no texto (o renderizador escapa HTML; ele aparece como texto).

## Passo 5 — Gerar a capa

```bash
node .claude/skills/blog-materia/gerar-capa.mjs --slug <slug> --categoria <categoria> \
  --sobretitulo "GUIA COMPLETO" --titulo "<Título curto>" --subtitulo "<Tema · Tema · Tema>"
node .claude/skills/blog-materia/svg-para-png.mjs <slug>
```

O primeiro comando desenha o SVG; o segundo o converte em **PNG 1600×900** (renderiza no Microsoft
Edge headless) e apaga o SVG. Use `--manter-svg` se quiser guardar o vetor.

- `--titulo`: até ~14 caracteres por linha; 2 linhas com `|` (ex.: `"Vestibulinho|Etec 2027"`).
- `--subtitulo`: 3 a 4 temas separados por ` · ` (até ~50 caracteres).
- Cores por categoria: enem = lime, vestibulares = gold, concursos = coral, dicas = ink, novidades = teal, plataforma = violet.
  Use `--cor` para diferenciar duas matérias seguidas da mesma categoria.
- Confira a capa abrindo o PNG com o Read — o texto não pode encostar nas decorações.

> A capa só aparece em produção depois do deploy do frontend (fica em `frontend/src/assets/blog/`).
> Se o usuário precisar publicar antes do deploy, ele pode enviar uma imagem pelo botão de capa do editor.

## Passo 6 — Salvar e validar

1. Salve em `docs/blog/posts/<slug>.md` (UTF-8). Formato:

```
---
title: "…"
slug: …
category: …
excerpt: …
tags: …, …, …
author: Equipe Sapiamente
cover: /assets/blog/<slug>.png
publishedAt: 2026-10-27T15:00:00Z
seoTitle: "…"
seoDescription: …
---
Abertura…
```

2. Valide o arquivo (front matter, slug, campos obrigatórios):

```bash
node scripts/blog/importar-posts.mjs --dry-run --only <slug>
```

3. Revise contra o checklist abaixo antes de entregar.

### Checklist de entrega

- [ ] Todo número/data/valor tem fonte; nada inventado; prazos vencidos no passado.
- [ ] Abertura + `[!RESUMO]` + seções `## 1.`, `## 2.`… + fechamento + rodapé de verificação.
- [ ] Calendário em ```` ```datas ````; comparações em tabela; "como fazer" em lista numerada.
- [ ] 3 a 6 caixas de destaque, não seguidas.
- [ ] Chamada da Sapiamente só com recurso real; pelo menos 1 link interno.
- [ ] Limites: title ≤ 200, excerpt ≤ 500, seoTitle ≤ 200, seoDescription ≤ 320; slug único.
- [ ] Capa em PNG 1600×900 (≤ 5 MB) gerada e conferida; `--dry-run` passou.

## Passo 7 — Responder ao usuário

Em poucas linhas:
- caminho do `.md` e da capa;
- como importar: **Admin → Conteúdo → Blog → Importar .md → conferir → Salvar**;
- o que foi **verificado e acrescentado**, o que foi **removido por falta de fonte** e o que ele
  ainda deve confirmar no site oficial;
- a lista de **fontes** (links markdown).

Não publique em produção nem rode o script contra a API de produção sem o usuário pedir.
