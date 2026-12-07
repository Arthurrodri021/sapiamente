# Google AdSense — Guia e Checklist

> Integração de anúncios **display** do Google AdSense no frontend, com **fallback a placeholder**
> e **gate por plano** (só o plano **gratuito** vê anúncios; Premium nunca).
> Publisher id do projeto: **`ca-pub-5142653450969334`** (`pub-5142653450969334`).

---

## Como funciona

- **`AdsService`** (`frontend/src/app/core/services/ads.service.ts`): carrega o `adsbygoogle.js` **uma
  única vez** e **só quando há `environment.adsenseClientId`** preenchido. Sem client id → no-op
  (placeholder). Carregado no boot em `app.ts` (site inteiro, em produção) — necessário para a
  verificação da conta e Auto Ads.
- **`<app-ad-slot>`** (`frontend/src/app/shared/components/ad-slot/`): componente reutilizável.
  - Com client id **e** um `slot` (data-ad-slot) → renderiza o `<ins class="adsbygoogle">` real.
  - Sem client id **ou** sem `slot` → mostra o **placeholder** (mesmo visual dos slots antigos).
  - Não decide o gate de plano: quem renderiza envolve com `@if (isFreePlan)`.
- **Gate por plano**: cada posição (menos a pública) fica sob `@if (isFreePlan)`. `isFreePlan` =
  `plano do usuário === 'free'` (Premium não renderiza o slot).
- **Ambientes**: `environment.prod.ts` tem o client id; **`environment.ts` (dev) fica vazio de
  propósito** — o AdSense não serve em `localhost` e a política proíbe anúncios em domínio não
  aprovado. Em dev vê-se sempre o placeholder.

### Liga-desliga no admin (Admin → Anúncios)
- Chaves em `app_settings` (migration **V82**), lidas por web e app em **`GET /api/ads/config`** (público).
  A resposta já vem com as flags **efetivas** (chave geral && plataforma && formato).
- **Botão geral** `ads.enabled` (salva na hora): desligado → nenhum anúncio na web nem no app.
- **Web:** `ads.web.enabled`, `banner_enabled`, `sidebar_enabled`, `vignette_enabled`,
  `trilha_vignette_every` (vinheta a cada N questões) e `vignette_skip_seconds`.
- **App:** `ads.app.enabled` (default **desligado**), `banner_enabled`, `rewarded_enabled`, `interstitial_enabled`,
  `trilha_interstitial_every` e `ads.reward.simulado_start_daily_limit`.
- Web: `AdsConfigService` (carregado no boot) — `<app-ad-slot kind="banner|sidebar|vignette">` some
  quando o formato está desligado. O gate por plano continua com quem renderiza (`isFreePlan`).

### Vinheta (web)
`VignetteService.show(placement)` + `<app-ad-vignette>` (montado na raiz): tela cheia com um bloco
336×280, botão "Continuar" liberado após `vignette_skip_seconds`. Só Free logado; Premium/visitante/
formato desligado passam direto. Pontos de chamada:
- **Trilha:** a cada `trilha_vignette_every` questões, ao avançar (nunca por cima do gabarito).
- **Simulado:** antes de criar a tentativa (cronômetro não corre) e ao finalizar (antes do resultado).
- **Desafios:** antes de iniciar Desafio Diário, Morte Súbita e Maratona (o diário tem relógio no servidor).

> ⚠️ **Política do AdSense:** bloco display dentro de um overlay próprio pode ser lido como "anúncio em
> pop-up". O formato oficial é a **vinheta do Auto Ads** (ligada no painel; o Google decide quando
> mostrar) ou o **interstitial do Google Ad Manager**. O componente é o único lugar a trocar — os
> pontos de chamada continuam os mesmos. Validar com o Google antes de ativar a vinheta em produção.

### Premiado (rewarded) no app — recompensas no servidor
- **Power-up em dobro** (Trilha): endpoint já existente `POST /api/roleta/powerups/grants/{id}/double`.
- **Simulado grátis:** `POST /api/exams/{id}/attempts` com `{ "adReward": true }` — Free começa sem
  gastar moedas/voucher; limite diário (`ads.reward.simulado_start_daily_limit`).
- **Ver nota completa:** `POST /api/attempts/{id}/unlock-score` — grava `exam_attempts.score_unlocked_at`
  e a nota daquela tentativa deixa de ser ofuscada (resultado e lista "Concluídos").
- **Moedas da Trilha (intersticial premiado):** `POST /api/ads/reward/trilha` — credita
  `ads.reward.trilha_coins` moedas (ledger `AD_REWARD`), limite diário `ads.reward.trilha_daily_limit`,
  recusa Premium e intersticial desligado.
- Toda recompensa fica em `ad_reward_events` (auditoria/limite). Hoje o servidor confia no cliente —
  **endurecer com a verificação server-side (SSV) do AdMob**.

### AdMob no app (SDK real — `google_mobile_ads`)
- **App ID** `ca-app-pub-5142653450969334~5407214190` fixo no `AndroidManifest.xml` (trocar = nova versão do app).
- **Blocos** em `app_settings` (migration **V84**), editáveis em **Admin → Anúncios →
  Blocos do AdMob** (validados no formato `ca-app-pub-…/…`) e entregues em `GET /api/ads/config` (`app.units`).
  Trocar um bloco vale na próxima abertura do app, sem nova versão.

| Chave | Bloco no AdMob | Formato | Onde |
|---|---|---|---|
| `ads.app.unit.banner_home` | Banner_tela_inicial | Banner | Início |
| `ads.app.unit.simulado_result_interstitial` | Prova_resultado | Intersticial | Fim do simulado, antes do resultado |
| `ads.app.unit.challenge_interstitial` | Prova_resultado (reuso) | Intersticial | Início dos desafios |
| `ads.app.unit.simulado_rewarded` | Prova_reward | Premiado | Simulado grátis + liberar nota |
| `ads.app.unit.trilha_rewarded_interstitial` | Trilha | Intersticial premiado | Trilha a cada N questões (tela de introdução com "Pular") |
| `ads.app.unit.powerup_rewarded` | Trilha_recompensa | Premiado | Dobrar power-up |

- **Testes:** debug sempre usa os blocos de teste do Google; APK de teste em release:
  `flutter build apk --release --dart-define=ENV=prod --dart-define=ADS_TEST=true`. Nunca clicar em anúncio
  real do próprio app. Build sem anúncio nenhum: `--dart-define=ADS=false`.
- Código: `mobile/lib/features/ads/` (`admob_ad_provider.dart`, `ad_service.dart`, `ads_config.dart`) e
  `mobile/lib/widgets/ad_slot.dart` (banner).

### Rewarded (anúncio recompensado) — NÃO é AdSense
O "dobrar power-up assistindo vídeo" na Trilha é um formato **recompensado**, que **não existe no
AdSense** (que é só display). Estado atual e plano:
- **Cenário C (atual):** na web, o dobrar power-up é um **placeholder simulado** (~1,2s) que credita o
  dobro. Ver `roleta.component.ts → watchAdAndDouble()`.
- **Cenário B (futuro):** rewarded real na web via **Google Ad Manager (GPT rewarded)**.
- **App mobile:** **AdMob rewarded** (Flutter) — implementado, ver "AdMob no app".

---

## Posições dos anúncios

| Posição | Arquivo | Tamanho | Gate |
|---|---|---|---|
| Dashboard (Início) | `modules/dashboard/dashboard.component.html` | 728×90 | Grátis |
| Trilha — rail lateral | `modules/roleta/roleta.component.html` | 300×600 | Grátis |
| Trilha — vinheta (a cada N questões, config do admin) | `shared/components/ad-vignette/` | 336×280 | Grátis |
| Simulado (início/fim) e Desafios (início) — vinheta | `shared/components/ad-vignette/` | 336×280 | Grátis |
| Resultado do simulado | `modules/simulados/simulado-execucao/simulado-execucao.component.html` | 728×90 | Grátis |
| Listagem/histórico de simulados | `modules/simulados/simulados.component.html` | 728×90 | Grátis |
| Rodapé da landing (público) | `modules/landing/landing.component.html` | responsivo | — (público) |

Os ids (`data-ad-slot`) ficam todos em **`frontend/src/app/core/config/ad-slots.ts`** (`AD_SLOTS`).
Enquanto um id estiver `''`, a posição mostra **placeholder** mesmo com o client id preenchido.

---

## Checklist para ativar em produção

### 1. Verificar a conta / propriedade do site  ✅ preparado no repo
- **Meta tag** oficial no `<head>`: `frontend/src/index.html` →
  `<meta name="google-adsense-account" content="ca-pub-5142653450969334">`.
- **`ads.txt`**: `frontend/public/ads.txt` (servido em `https://sapiamente.com/ads.txt`):
  ```
  google.com, pub-5142653450969334, DIRECT, f08c47fec0942fa0
  ```
- Após o **deploy**, submeter o site para revisão no painel AdSense. A aprovação de conteúdo é a
  análise do Google (pode levar dias/semanas).

### 2. Client id  ✅ feito
- `frontend/src/environments/environment.prod.ts` → `adsenseClientId: 'ca-pub-5142653450969334'`.
- `environment.ts` (dev) permanece `''`.

### 3. Criar os ad units e ligar cada `slot`  ⬜ pendente (depende do painel)
No painel: **Anúncios → Por unidade de anúncio → Display**. Crie um por posição, copie o número
`data-ad-slot` e cole na chave correspondente de `core/config/ad-slots.ts` (`dashboard`,
`simuladosLista`, `simuladoResultado`, `landingRodape`, `trilhaRail`, `vinheta`).

### 4. (Se o AdSense exigir) snippet de script no `<head>`  ⬜ opcional
Hoje o script é injetado em runtime pelo `AdsService` no boot (prod). Se a verificação pedir o snippet
no HTML, adicionar em `index.html`:
```html
<script async src="https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=ca-pub-5142653450969334" crossorigin="anonymous"></script>
```
O `AdsService` detecta e **não duplica** o script.

---

## Divisão de trabalho

- **Você (painel/DNS):** aprovar a conta, criar os ad units, obter os `data-ad-slot`.
- **No repo (código):** preencher `adsenseClientId` (✅), meta tag (✅), `ads.txt` (✅) e colar cada
  `data-ad-slot` no `slot` das posições (⬜ quando os ids existirem).

---

## Arquivos de referência

| Arquivo | Papel |
|---|---|
| `frontend/src/app/core/services/ads.service.ts` | Carrega o script (idempotente); `enabled`/`clientId`/`push` |
| `frontend/src/app/core/services/ads-config.service.ts` | Liga-desliga do admin (`GET /api/ads/config`) |
| `frontend/src/app/core/services/vignette.service.ts` + `shared/components/ad-vignette/` | Vinheta |
| `frontend/src/app/core/config/ad-slots.ts` | Ids dos blocos (`data-ad-slot`) por posição |
| `backend/.../modules/ads/` | `AdsService`/`AdsController`, `ad_reward_events` (V82) |
| `frontend/src/app/shared/components/ad-slot/` | Componente `<app-ad-slot>` (real × placeholder) + spec |
| `frontend/src/app/app.ts` | Carrega o script no boot (prod) |
| `frontend/src/environments/environment*.ts` | `adsenseClientId` (prod preenchido, dev vazio) |
| `frontend/src/index.html` | Meta tag de verificação |
| `frontend/public/ads.txt` | Autorização do publisher |
