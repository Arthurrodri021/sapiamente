# Monetização

## Objetivo

Criar um modelo inicial barato, simples de operar e preparado para escalar.

O sistema deve suportar:
- plano gratuito com anúncios e limites;
- planos pagos sem anúncios;
- assinaturas mensais;
- assinaturas anuais;
- possibilidade futura de planos para professores, escolas ou empresas.

## Gateway recomendado para MVP

### 1. Asaas

Recomendação principal para início no Brasil.

Pontos fortes:
- sem mensalidade para começar;
- Pix;
- boleto;
- cartão;
- assinaturas;
- API relativamente simples;
- bom encaixe para SaaS brasileiro.

Uso recomendado:
- plano mensal;
- plano anual;
- cobrança recorrente;
- webhook de pagamento confirmado;
- webhook de pagamento atrasado/cancelado.

### 2. Mercado Pago

Boa alternativa para MVP, especialmente pela familiaridade da marca.

Pontos fortes:
- Checkout Pro rápido;
- Checkout Transparente para evolução;
- Pix, boleto e cartão;
- boa documentação;
- confiança para usuário final.

Ponto de atenção:
- pode ficar menos elegante para SaaS recorrente avançado quando comparado a soluções mais especializadas.

### 3. Stripe

Boa opção futura, especialmente se o produto crescer internacionalmente ou precisar de gestão robusta de assinaturas.

Pontos fortes:
- excelente API;
- ótima gestão de assinaturas;
- webhooks fortes;
- boa escalabilidade;
- bom ecossistema.

Ponto de atenção:
- pode ser mais complexo para início local dependendo da operação, impostos e país.

## Arquitetura recomendada

Não acoplar o sistema diretamente ao gateway.

Criar uma abstração:

```text
PaymentProvider
  - createCheckout()
  - createSubscription()
  - cancelSubscription()
  - handleWebhook()
  - getPaymentStatus()
```

Implementações possíveis:

```text
AsaasPaymentProvider
MercadoPagoPaymentProvider
StripePaymentProvider
```

Assim o MVP pode começar com Asaas e migrar no futuro sem reescrever a regra de negócio.

## Planos sugeridos

### Gratuito

Recursos:
- simulados básicos;
- histórico limitado;
- dashboard básico;
- anúncios;
- recomendações limitadas ou mockadas;
- acesso parcial a relatórios.

Limites possíveis:
- número de simulados por mês;
- histórico dos últimos resultados;
- sem relatório avançado;
- sem exportação;
- anúncios ativos.

### Premium mensal

Recursos:
- sem anúncios;
- simulados ilimitados ou limite alto;
- dashboard completo;
- histórico completo;
- análise por disciplina;
- metas;
- ranking;
- recomendações futuras com IA.

### Premium anual

Mesmos recursos do mensal com desconto.

### Futuro: Professor/Escola

Recursos:
- turmas;
- relatórios por aluno;
- criação de simulados;
- painel de acompanhamento;
- convites;
- gestão de desempenho por grupo.

## Onde colocar anúncios

Anúncios devem aparecer apenas onde não quebram foco, estudo ou confiança.

Locais recomendados:
- dashboard gratuito, em uma coluna lateral discreta;
- página de resultado após finalizar simulado;
- página de histórico;
- tela de listagem de simulados;
- rodapé de páginas públicas;
- área entre blocos de conteúdo, nunca dentro da questão.

Locais a evitar:
- tela de login;
- tela de cadastro;
- dentro do enunciado;
- entre alternativas;
- durante o cronômetro do simulado;
- pop-ups;
- intersticiais antes de responder;
- qualquer posição que pareça botão ou alternativa.

Regra de UX:
- durante o simulado, o aluno deve estudar sem distração;
- anúncios podem aparecer antes ou depois da sessão, não no meio da experiência crítica.

## Eventos úteis para medir monetização

- `ad_impression`;
- `ad_click`;
- `plan_viewed`;
- `checkout_started`;
- `subscription_created`;
- `subscription_cancelled`;
- `payment_failed`;
- `payment_confirmed`;
- `upgrade_banner_clicked`.

## Entidades prováveis

- `plans`;
- `subscriptions`;
- `payments`;
- `payment_events`;
- `ad_events`;
- `feature_limits`;
- `feature_usage`.

