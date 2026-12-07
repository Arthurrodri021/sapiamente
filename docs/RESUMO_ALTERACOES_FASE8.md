# Resumo das novidades — Gamificação & Economia (Fase 8)

> Documento para apresentar, em linguagem simples, o que mudou no sistema nesta entrega.
> Versão **0.11.0**. Foco: novas funcionalidades e regras de negócio.

---

## Visão geral

Esta entrega trouxe a **economia do app** (moedas e vidas) e um **painel de administração** onde
dá para configurar quase tudo sem precisar de programador. A ideia central é:

- O **plano Gratuito (Free)** usa moedas e vidas como "combustível".
- O **plano Premium** não tem essas limitações — joga à vontade.
- O **Admin** controla os valores, preços e pode dar moedas/vidas a qualquer aluno.

---

## 1. Moedas 🪙

As moedas são a "economia" do aluno Free.

**Como o aluno ganha moedas:**
- Acertando questões na **Roleta**.
- Fazendo **login todo dia** (bônus diário).
- **Comprando** pacotes de moedas (Loja, na tela de Planos).
- O Admin também pode **conceder** moedas manualmente.

**Para que servem:**
- **Iniciar um simulado** custa moedas para quem é Free (valor padrão: **150 moedas** por simulado).
- O Premium inicia simulados **de graça e ilimitado**.

**Regras:**
- Se o aluno Free não tiver moedas suficientes, aparece o aviso *"Moedas insuficientes, compre ou ganhe
  mais moedas ou assine o Premium…"* e ele é levado para a tela de Planos.
- Continuar um simulado já começado **não cobra de novo** (só o início custa).
- Todo o histórico de moedas fica registrado (entradas e saídas).

---

## 2. Vidas (corações) ❤️

As vidas valem para a **Roleta** e são exclusivas do plano **Free**.

**Regras:**
- O aluno Free começa com **5 corações** (máximo padrão).
- A cada **erro** na Roleta, perde **1 coração**.
- Quando os corações acabam (chega a 0), ele é levado para a tela de **Planos**, com uma mensagem para
  **assinar o Premium** ou **aguardar a recarga**, mostrando um **cronômetro em tempo real** até a próxima recarga.
- Os corações **recarregam sozinhos** de tempos em tempos (intervalo padrão: **5 horas**), voltando ao máximo.
- O **Premium não perde corações** — joga sem limite.

**Detalhe visual:** ao perder um coração, aparece uma animação de **coração se partindo** no centro da
tela, e o contador de corações no topo atualiza na hora.

---

## 3. Simulados — o que mudou

- A lista de simulados agora mostra, em cada card, **o custo** (a moeda animada com o valor) ou **"Grátis"**
  para quem é Premium.
- Provas que o aluno **já começou** aparecem como **"Continuar"** (sem cobrar de novo).
- A aba **"Em andamento"** mostra **todos** os simulados iniciados, não só o último.
- A tela de **resultado** do simulado ficou maior, organizada em duas colunas e centralizada, mostrando
  tudo sem precisar rolar a página.

---

## 4. Roleta — filtros viraram Premium

- Os filtros de **Prova** e **Dificuldade** na Roleta agora são um **recurso Premium**.
- O aluno Free vê a Roleta normalmente, mas no lugar dos filtros aparece um convite para assinar o Premium.

---

## 5. Loja de moedas 🛒

- Na tela de **Planos** existe a seção **"Pacotes de moedas"**, onde o aluno pode **comprar moedas**.
- Os pacotes (quantidade, bônus e preço) são configuráveis pelo Admin.
- *Observação:* no ambiente de testes a compra credita as moedas na hora. A cobrança real pelo gateway de
  pagamento (mesmo usado nos planos) ainda será ligada para produção.

---

## 6. Painel do Administrador ⚙️

Tudo que é "número de regra" agora pode ser ajustado pelo Admin, sem mexer no código:

**Configurações:**
- **Parâmetros do sistema** — uma lista de valores ajustáveis: custo do simulado, moedas por acerto,
  bônus de login, máximo de corações, tempo de recarga, critério de desempate do ranking, ligar/desligar
  a Loja, etc. Edita e salva — passa a valer na hora.
- **Conceder moedas/vidas** — o Admin informa o e-mail de um aluno e adiciona moedas e/ou define as vidas dele.

**Planos & preços:**
- Editar o **preço** de cada plano e ativar/desativar.
- Editar o **preço dos pacotes de moedas** da Loja.

**Visual:** os cards de todas as telas do Admin ganharam espaçamento (antes ficavam colados).

---

## 7. Outros ajustes

- Removido o botão flutuante de troca de cor do sistema (a identidade visual já é a padrão).
- Correção na **trilha de progresso**: contas antigas (que tinham concluído a trilha menor) voltaram a
  exibir o ponto atual com a animação.

---

## O que ainda está por vir (próximos passos)

Estas partes foram planejadas mas **ainda não entraram**:

- **Ranking** de alunos (geral, semanal e mensal).
- **Desafios e metas** (diárias/semanais).
- **Conquistas automáticas** (desbloquear sozinho ao atingir objetivos).
- **Cobrança real** da compra de moedas em produção.
- Algumas telas do Admin (Usuários, Cupons, Conteúdo, Painel de métricas) ainda são de demonstração.

---

*Em caso de dúvida sobre as regras/valores, todos os parâmetros padrão estão visíveis e editáveis em
**Admin → Configurações**.*
