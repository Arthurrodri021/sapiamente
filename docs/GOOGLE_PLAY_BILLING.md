# Google Play Billing — assinatura Premium no app

O app Android vende a assinatura Premium pelo Google Play (regra da Play Store para conteúdo
digital). A web continua no Asaas. As duas pontas gravam na mesma tabela `subscriptions`, então
quem assina num lugar é Premium no outro.

## Como funciona

```
App (in_app_purchase)            Backend                               Google
1. lista os produtos   ─────────────────────────────────────────────► preço em R$
2. compra              ─────────────────────────────────────────────► purchaseToken
3. POST /api/billing/google/verify {productId, purchaseToken}
                                 4. subscriptionsv2.get        ─────► estado real
                                 5. subscriptions (GOOGLE_PLAY, validade = expiryTime)
                                 6. acknowledge (senão o Google estorna em 3 dias)
                                 7. POST /api/billing/webhook/google ◄── Pub/Sub (renovou,
                                    cancelou, suspendeu, estornou) → re-consulta a API
```

- **Produtos:** `plans.google_product_id` liga o plano ao produto do Play
  (`premium-monthly` → `premium_monthly`, `premium-annual` → `premium_annual`; a V100 criou
  com `premium_mensal`/`premium_anual` e a V103 corrigiu para os ids criados no Play).
  `GET /api/plans` devolve `googleProductId` e o app consulta esses ids no Play.
- **Dono da compra:** o app envia o id do usuário (`GET /api/users/me` → `id`) como
  `obfuscatedAccountId` (no `in_app_purchase`: `applicationUserName`). O backend recusa uma
  compra de outra conta, e um token nunca muda de dono (`google_play_purchases`).
- **Estados:** ativa, em carência e cancelada (renovação desligada) mantêm o Premium até
  `expiryTime`; suspensa/pausada vira `PAST_DUE` (sem Premium); expirada vira `EXPIRED`;
  estorno vira `CANCELLED` na hora; pendente (ainda não pago) não libera nada.
- **Troca de plano:** o token novo traz `linkedPurchaseToken`; a assinatura do token antigo é
  encerrada (`INACTIVE`).
- **Rede de segurança:** `GooglePlayRenewalJob` (a cada 30 min) re-consulta compras que vencem
  na próxima hora ou venceram nos últimos 2 dias, caso uma notificação de renovação se perca.
- **Restaurar compras:** o app chama o mesmo `verify` ao abrir (idempotente).
- **Cancelar:** só na Play Store. `DELETE /api/billing/subscription/{id}` recusa assinatura
  `GOOGLE_PLAY`, e a tela de Planos (web) mostra o aviso no lugar do botão.
- **Preço e cupons:** o preço do app é o do Play Console (editar no admin não muda o app) e
  os cupons do sistema não valem no Play.

## Configuração (uma vez)

1. **Play Console → Configuração → Perfil de pagamentos:** criar a conta de comerciante.
2. **Chave de release do app (upload key):** compras só funcionam em app enviado ao Play e
   assinado com ela. Enviar um build para a faixa de **teste interno**.
3. **Monetizar → Produtos → Assinaturas:** criar `premium_monthly` (plano básico mensal,
   renovação automática) e `premium_annual` (plano básico anual). Os ids precisam ser
   exatamente esses. Os preços são definidos aqui.
4. **Conta de serviço:**
   - Google Cloud (mesmo projeto do Play) → ativar a **Google Play Android Developer API**;
   - IAM → Contas de serviço → criar → Chaves → Adicionar chave → JSON;
   - Play Console → Usuários e permissões → Convidar o e-mail da conta de serviço → permissões
     do app: **Ver dados financeiros** e **Gerenciar pedidos e assinaturas**. Pode levar
     algumas horas para valer.
5. **Notificações em tempo real:**
   - Google Cloud → Pub/Sub → criar tópico (ex.: `play-billing`) e dar ao
     `google-play-developer-notifications@system.gserviceaccount.com` o papel
     **Publicador do Pub/Sub** no tópico;
   - criar uma assinatura **push** no tópico com o endpoint
     `https://api.sapiamente.com/api/billing/webhook/google?token=SEGREDO`;
   - Play Console → Monetizar → Configuração da monetização → informar o tópico e clicar em
     **Enviar notificação de teste** (o log mostra `event=google_play_rtdn_test`).
6. **Testadores de licença:** Play Console → Configuração → Teste de licença → adicionar os
   e-mails. Para eles a compra não cobra e a assinatura mensal renova a cada 5 minutos.

## Variáveis de ambiente (backend)

| Variável | Valor |
|---|---|
| `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON` | JSON da chave, em base64 numa linha (`base64 -w0 chave.json`). Vazio = desativado. |
| `GOOGLE_PLAY_RTDN_TOKEN` | O `SEGREDO` da URL de push (ex.: `openssl rand -hex 32`). Obrigatório em prod. |
| `GOOGLE_PLAY_PACKAGE_NAME` | `com.sapiamente.sapiamente_app` (default). |

⚠️ O deploy **não** sincroniza o `docker-compose.yml` da VPS: adicionar as três linhas no bloco
`environment:` do serviço `backend` em `/root/answer/docker-compose.yml`, preencher o `.env` e
rodar `docker compose up -d backend`.

## Código

- `modules/billing/GooglePlayBillingService` — verificação, sincronização, notificações.
- `modules/billing/GooglePlayBillingController` — `POST /api/billing/google/verify` (logado,
  20/min) e `POST /api/billing/webhook/google` (público, protegido pelo `?token=`).
- `modules/billing/GooglePlayRenewalJob` — re-consulta das renovações.
- `shared/payment/googleplay/` — cliente da Google Play Developer API e token OAuth da conta
  de serviço (JWT RS256 assinado com a chave do JSON, sem dependência extra).
