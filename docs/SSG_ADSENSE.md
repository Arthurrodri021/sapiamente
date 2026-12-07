# SSG / Prerender — camada TEMPORÁRIA para aprovar o Google AdSense

> ⚠️ **Esta é uma mudança temporária.** O objetivo é **passar na revisão do AdSense**
> (reprovava com "conteúdo de pouca qualidade"). Depois de **aprovado**, a decisão do dono é
> **reverter para a estrutura antiga** (SPA puro, sem prerender). O passo a passo de reversão
> está no fim deste documento.
>
> Branch de implementação: `feature/ssr-frontend` (criada a partir de `main`, 2026-11-17).

---

## Por que isto existe

O site é um SPA Angular servido como **assets estáticos** no Cloudflare. Antes desta mudança, o
HTML cru de **toda** página pública era um casco vazio (`<app-root></app-root>` + só o `<title>`);
todo o conteúdo era injetado por JavaScript. O revisor do AdSense avalia o HTML e via páginas
"sem conteúdo" → **reprovava por conteúdo de pouca qualidade**.

A correção: **prerenderizar** (SSG) as páginas públicas no build, gerando HTML com o conteúdo
real dentro. O crawler passa a ver texto de verdade (landing, blog, artigos, termos…).

> Decisão (dono): foi avaliado **SSR em tempo real** × **SSG (prerender)**. Escolhido **SSG** por
> resolver o AdSense **sem mudar a infra de deploy** e com risco baixo. Artigo novo do blog só vira
> HTML indexável no **próximo deploy** — como o CI faz deploy automático no push da `main`, na
> prática isso é transparente.

---

## O que foi feito (modo de renderização)

- **Angular 21 hybrid rendering** com `outputMode: "static"` (SSG puro — **não** há servidor em
  runtime; só HTML estático no build).
- **Prerender** (RenderMode.Prerender) apenas das rotas **públicas e ricas em texto**:
  `/`, `/blog`, `/blog/:slug` (slugs descobertos na API pública no build), `/termos`,
  `/privacidade`, `/exclusao-conta`, `/fale-conosco`.
- Todo o resto (app logado, `/trilha`, `/simulados`, `/desafios`, `/ranking`, `/planos`, `auth`,
  `admin`, `/trilha-demo`) continua **CSR** (shell `index.csr.html`), pois é interativo
  (ApexCharts/Lottie) e/ou não tem valor de SEO textual.
- **Sem hidratação** (`provideClientHydration` NÃO foi adicionado) de propósito: o HTML
  prerenderizado é só um **snapshot para o crawler**; no cliente o app re-renderiza por completo.
  Isso zera o risco de *hydration mismatch* e de regressão de comportamento.

### Comportamento no Cloudflare (deploy inalterado)
- `wrangler.jsonc` continua servindo `dist/frontend/browser` com `not_found_handling:
  single-page-application`. **Nenhuma mudança de deploy foi necessária.**
- Rotas prerenderizadas têm cada uma seu `index.html` → servidas direto (conteúdo real).
- Rotas de app (sem arquivo) caem no **fallback SPA**, que serve `/index.html` (a **landing**
  prerenderizada); como não há hidratação, o Angular re-renderiza e navega para a rota correta no
  cliente. Efeito colateral conhecido: num *cold load* de uma rota de app, há um brevíssimo flash
  da landing antes do JS assumir. Aceitável para esta fase (rotas de app são acessadas por
  navegação interna e/ou exigem login).

---

## Arquivos

### Novos (apagar na reversão)
| Arquivo | Papel |
|---|---|
| `frontend/src/main.server.ts` | Entry do servidor usado só no build (recebe/repasse de `BootstrapContext`). |
| `frontend/src/server-polyfills.ts` | Shim de `localStorage`/`sessionStorage` no Node (o SSR não os fornece). |
| `frontend/src/app/app.config.server.ts` | `provideServerRendering(withRoutes(...))`; **sem** hidratação. |
| `frontend/src/app/app.routes.server.ts` | Modo de render por rota + `getPrerenderParams` dos slugs do blog. |

### Editados (reverter com cuidado)
| Arquivo | Mudança | Como reverter |
|---|---|---|
| `frontend/angular.json` | Adicionadas `server` + `outputMode: "static"` em `build.options`. | Remover as 2 chaves. |
| `frontend/package.json` | Deps `@angular/ssr` + `@angular/platform-server`. | Remover as 2 deps + `npm install`. |
| `frontend/src/app/app.config.ts` | `withFetch()` no `provideHttpClient`. | Pode manter (inócuo) ou remover. |
| `frontend/src/app/app.ts` | Boot-calls (ads/analytics/signupOrigin) guardados com `isPlatformBrowser`. | Remover o `if`, manter o corpo. |
| `frontend/src/app/core/services/theme.service.ts` | 3 effects que tocam `document` guardados com `isPlatformBrowser`. | Remover os `if (!this.isBrowser) return;`. |
| `frontend/src/app/shared/components/lottie-icon/lottie-icon.component.ts` | `load()` só no browser. | Remover o guard e o campo `isBrowser`. |
| `frontend/src/app/modules/blog/blog-post/blog-post.component.ts` | `enhanceProse()` (DOM vivo + MathJax) só no browser. | Remover o guard. |
| `frontend/wrangler.jsonc` | Só comentário explicativo (sem mudança funcional). | Remover o comentário. |

> As guardas `isPlatformBrowser` são, na prática, **corretas em qualquer cenário** (esse código é
> intrinsecamente de browser). Podem até ser mantidas na reversão sem prejuízo — só o
> prerender/SSR em si é que é descartado.

---

## Como verificar que está funcionando

```bash
cd frontend
npm run build            # deve terminar com "Prerendered 12 static routes."
# conferir conteúdo real no HTML (não só o <title>):
node -e "const fs=require('fs');const h=fs.readFileSync('dist/frontend/browser/index.html','utf8').replace(/<script[\s\S]*?<\/script>/g,'').replace(/<style[\s\S]*?<\/style>/g,'').replace(/<[^>]+>/g,' ').replace(/\s+/g,' ').trim();console.log(h.length,'chars visíveis');console.log(h.slice(0,300));"
```
Esperado: landing com ~5 mil chars visíveis; `dist/frontend/browser/blog/<slug>/index.html` com o
corpo do artigo; `index.csr.html` quase vazio (shell das rotas de app).

Depois do deploy, validar no **Google Search Console → Inspeção de URL → Ver página rastreada**
(`/`, `/blog`, um `/blog/<slug>`): o HTML renderizado precisa conter o texto.

---

## ✅ Reversão (fazer **após a aprovação do AdSense**)

1. `git checkout feature/app-mobile` (ou a branch de trabalho atual) e **não** mergear a parte de SSG,
   **ou** numa branch nova a partir da `main` já com SSG:
   - apagar os 4 arquivos novos (`main.server.ts`, `server-polyfills.ts`, `app.config.server.ts`,
     `app.routes.server.ts`);
   - em `angular.json`, remover `server` e `outputMode` de `build.options`;
   - em `package.json`, remover `@angular/ssr` e `@angular/platform-server` e rodar `npm install`
     (com npm 11 via `corepack npm@11.11.0 …` — o npm 6 da máquina corrompe o lockfile);
   - (opcional) reverter os guards `isPlatformBrowser` em `app.ts`, `theme.service.ts`,
     `lottie-icon.component.ts`, `blog-post.component.ts` (ou mantê-los — são inócuos);
   - (opcional) remover `withFetch()` do `app.config.ts`;
   - remover o comentário do `wrangler.jsonc`.
2. `npm run build` → deve voltar a gerar o SPA puro (um `index.html` que é o shell).
3. `npx ng test --watch=false` → suíte verde.
4. Atualizar este doc e o `PROGRESSO.md` marcando a reversão como concluída.

> Alternativa mais limpa de reverter: como a `main` **antes** desta branch já era o SPA puro,
> dá para gerar um diff/revert do commit de SSG e aplicá-lo.
