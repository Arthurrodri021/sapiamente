<div align="center">

<img src="frontend/src/assets/mascote/projeto-answer-sapo-gamificacao-512.png" alt="Mascote da Sapiamente" width="160" />

# Sapiamente

**Plataforma de simulados e estudo gamificado para ENEM, vestibulares e concursos.**

Faça simulados com nota no estilo do ENEM, pratique em trilhas de questões, dispute ligas semanais
e acompanhe a sua evolução, tudo num só lugar.

![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4-6DB33F?logo=springboot&logoColor=white)
![Angular](https://img.shields.io/badge/Angular-21-DD0031?logo=angular&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![TypeScript](https://img.shields.io/badge/TypeScript-5.9-3178C6?logo=typescript&logoColor=white)

</div>

> **Repositório de demonstração.** Este é o código da Sapiamente publicado para mostrar o que foi
> construído. Ele não contém chaves, senhas nem configurações de produção, e os serviços externos
> (pagamento, e-mail, armazenamento de imagens) ficam em modo simulado quando o projeto roda localmente.

---

## Sumário

- [O que é a Sapiamente](#o-que-é-a-sapiamente)
- [Para quem estuda](#para-quem-estuda)
- [Para quem administra](#para-quem-administra)
- [Destaques técnicos](#destaques-técnicos)
- [Tecnologias](#tecnologias)
- [Arquitetura](#arquitetura)
- [Rodar localmente](#rodar-localmente)
- [Testes](#testes)
- [Documentação complementar](#documentação-complementar)

---

## O que é a Sapiamente

A Sapiamente nasceu para resolver um problema comum de quem se prepara para provas: estudar muito sem
saber se está evoluindo. A plataforma junta **prática de questões**, **correção realista** e
**elementos de jogo** (XP, níveis, ofensiva, ligas e conquistas) para transformar o estudo em um hábito
diário e mostrar, com números, onde o aluno está melhorando e onde ainda precisa de atenção.

O primeiro foco é o **ENEM**, mas a plataforma foi pensada desde o início para outras provas:
vestibulares (como a FUVEST), concursos, OAB e residência.

---

## Para quem estuda

### 📝 Simulados com nota no estilo ENEM
- Provas completas com cronômetro, pausa e retomada (o tempo continua certo mesmo se a página recarregar).
- Questões com imagens e com fórmulas matemáticas e químicas bem formatadas.
- Escolha da língua estrangeira (inglês ou espanhol) nas provas que têm essa opção.
- **Nota pela TRI** (Teoria de Resposta ao Item), o mesmo modelo que o INEP usa: duas pessoas com o
  mesmo número de acertos podem ter notas diferentes, conforme a coerência das respostas.
- Resultado por área e por disciplina, tempo médio por questão e revisão completa com **comentário
  didático em cada alternativa** (por que a certa está certa e onde cada errada escorrega).

### 🛤️ Trilha de questões
- Prática rápida por disciplina, com **dificuldade adaptativa**: acertou várias seguidas, a próxima fica mais difícil.
- XP e moedas a cada acerto, corações que limitam os erros no plano gratuito e **power-ups**
  (pular questão, eliminar alternativas, revelar a resposta, ganhar um coração).
- **Trilha Infinita** com todas as questões de um tipo de prova.
- Trilhas organizadas por **seção de estudo** (Vestibular, Concurso, OAB, Residência), escolhida no primeiro acesso.

### 🏆 Desafios, ranking e ligas
- **Desafio do Dia:** as mesmas 5 questões para todo mundo, uma tentativa por dia.
- **Morte Súbita:** dificuldade crescente e uma vida só; vale a maior sequência de acertos.
- **Maratona:** sem fim, com multiplicador de combo a cada sequência de acertos.
- **Ligas semanais** com salas de cerca de 30 pessoas, promoção e rebaixamento entre seis divisões.
- Metas diárias e semanais com recompensas.

### 🔁 Revisar meus erros
Toda questão errada, em qualquer modo, entra numa fila de **repetição espaçada** e volta para revisão
até ser dominada.

### 🎁 Progresso e motivação
- Níveis, ofensiva de dias de estudo, medalhas animadas e coleção de avatares.
- Calendário de recompensas por acesso diário, com presente semanal.
- Perfil com gráfico de evolução, desempenho por área e estatísticas de estudo.
- Modo escuro e modo de alto contraste.

### 📰 Blog
Artigos públicos sobre ENEM, vestibulares, métodos de estudo e uso da plataforma.

### Plano gratuito e Premium
O plano gratuito dá acesso à prática do dia a dia, com anúncios e alguns limites. O Premium tira os
anúncios e libera recursos como a nota completa do simulado, corações ilimitados e filtros avançados.

> Quem quiser experimentar sem criar conta pode jogar uma **amostra da Trilha** direto na página inicial.

---

## Para quem administra

A plataforma tem um **painel administrativo** separado, acessível só para administradores:

- **Provas:** importação por arquivo JSON ou **PDF com gabarito** (a extração do PDF monta a prova
  automaticamente), envio das imagens das questões, revisão com pré-visualização igual à do aluno e
  publicação.
- **Correção TRI:** importação dos parâmetros oficiais dos itens e da equalização para a escala do INEP.
- **Moderação:** fila de questões reportadas pelos alunos, com histórico.
- **Negócio:** usuários, planos e preços, cupons, pacotes de moedas, desafios e mensagens do Fale Conosco.
- **Inteligência:** onde os alunos mais erram, questões com gabarito suspeito e funil de conversão para o Premium.
- **Conteúdo:** editor do blog em Markdown com pré-visualização, trilhas e catálogo de power-ups.
- **Configurações em tempo real:** custos, recompensas e regras da gamificação ajustáveis sem novo deploy.
- **Saúde do sistema:** requisições, erros, latência e logs.

---

## Destaques técnicos

| Tema | O que foi feito |
|------|-----------------|
| **Correção TRI** | Motor próprio do modelo logístico de 3 parâmetros com estimativa EAP, sem bibliotecas externas. Usa os parâmetros calibrados do INEP quando existem, cai para uma estimativa quando não existem e sempre informa a procedência da nota. |
| **Arquitetura modular** | Backend dividido em módulos de domínio (provas, trilha, desafios, ligas, cobrança, blog…) e frontend com componentes standalone, Signals e carregamento sob demanda das telas. |
| **Provedores trocáveis** | Pagamento, e-mail e armazenamento de imagens ficam atrás de interfaces internas, com implementações simuladas para desenvolvimento. Trocar de fornecedor não mexe na regra de negócio. |
| **Segurança** | Autenticação JWT com renovação e revogação de sessão, login com Google, controle de acesso por papel e por dono do dado, limite de requisições, cabeçalhos de segurança, validação de uploads pelo conteúdo real do arquivo e proteções contra farm de recompensas. |
| **Banco versionado** | Cerca de 100 migrations Flyway; o banco é criado do zero automaticamente ao subir o backend. |
| **Gamificação consistente** | Economia de moedas com extrato imutável, créditos idempotentes e regras parametrizáveis no admin. |
| **Observabilidade** | Métricas (Prometheus), logs centralizados (Loki), painéis (Grafana), alertas e rastreamento de erros (Sentry). |
| **SEO** | Páginas públicas pré-renderizadas, sitemap, dados estruturados e metadados por página. |
| **Experiência** | Fórmulas com MathJax, animações Lottie autorais, tema claro/escuro e layout responsivo. |

---

## Tecnologias

| Camada | Tecnologias |
|--------|-------------|
| **Frontend** | Angular 21, TypeScript, Signals, RxJS, Angular Material, TailwindCSS, ApexCharts, MathJax, Lottie |
| **Backend** | Java 21, Spring Boot 3.4, Spring Security, Spring Data JPA, Flyway, OpenAPI/Swagger |
| **Banco de dados** | PostgreSQL (H2 em memória nos testes) |
| **Infraestrutura** | Docker, GitHub Actions, Cloudflare, armazenamento de objetos compatível com S3 |
| **Observabilidade** | Micrometer, Prometheus, Loki, Grafana, Alertmanager, Sentry |
| **Testes** | JUnit 5, Mockito, Vitest |

---

## Arquitetura

```mermaid
flowchart LR
    A[Navegador<br/>Angular] -->|REST + JWT| B[API<br/>Spring Boot]
    B --> C[(PostgreSQL)]
    B --> D[Armazenamento<br/>de imagens]
    B --> E[E-mail<br/>transacional]
    B --> F[Gateway de<br/>pagamento]
    A -->|imagens das questões| D
```

```
.
├── backend/          API Spring Boot (módulos de domínio, segurança, migrations)
├── frontend/         Aplicação Angular (aluno, painel admin, landing e blog)
├── db/               Scripts SQL de apoio
├── docs/             Documentação técnica e de produto
├── observability/    Configuração de Prometheus, Loki, Grafana e alertas
├── ops/              Scripts operacionais
└── scripts/          Ferramentas (geração de animações, importação de conteúdo, TRI)
```

---

## Rodar localmente

Para explorar o projeto na sua máquina não é preciso nenhum serviço externo: e-mail, pagamento e
imagens funcionam em modo simulado.

### Pré-requisitos

- Java 21 e Maven 3.9+
- Node.js 20+
- PostgreSQL 16+

### 1. Banco de dados

Crie um banco vazio no PostgreSQL local. As tabelas são criadas automaticamente na primeira vez que o
backend sobe.

```sql
CREATE DATABASE sapiamente;
```

### 2. Backend

Copie o arquivo de exemplo e preencha com **valores seus** (dados de acesso ao banco local e um segredo
qualquer para assinar os tokens):

```bash
cd backend
cp .env.example .env
mvn spring-boot:run
```

A API sobe em `http://localhost:8080`, com a documentação interativa em
`http://localhost:8080/swagger-ui.html`.

### 3. Frontend

```bash
cd frontend
npm install
npm start
```

A aplicação abre em `http://localhost:4200`.

### 4. Primeiro acesso

1. Crie uma conta em `http://localhost:4200/auth/register`.
2. Em modo local nenhum e-mail é enviado: o **link de confirmação aparece no console do backend**.
   Abra esse link no navegador para ativar a conta.
3. Para acessar o painel administrativo, dê à sua conta o papel de administrador direto no banco:

   ```sql
   INSERT INTO user_roles (user_id, role_id)
   SELECT u.user_id, r.role_id
   FROM users u CROSS JOIN roles r
   WHERE u.email = 'seu-email@exemplo.com' AND r.name = 'ADMIN';
   ```

   Saia e entre de novo para o acesso valer.
4. No painel, em **Provas**, importe o arquivo de exemplo `docs/enem_2025_d2.json` e publique a prova.
   Ela passa a aparecer em Simulados e as questões alimentam a Trilha.

> O login com Google, o envio real de e-mails, as imagens das questões e os pagamentos dependem de
> contas próprias nesses serviços e são opcionais para explorar o projeto.

---

## Testes

```bash
# Backend (usa banco H2 em memória, sem precisar de PostgreSQL)
cd backend
mvn test

# Frontend
cd frontend
npm test -- --watch=false
```

São mais de 800 testes no backend e mais de 300 no frontend, cobrindo regras de negócio, segurança,
correção TRI, gamificação e serviços HTTP.

---

## Documentação complementar

| Documento | Conteúdo |
|-----------|----------|
| [`docs/CORRECAO_TRI.md`](docs/CORRECAO_TRI.md) | Como a nota TRI é calculada |
| [`docs/TRI_REGRAS.md`](docs/TRI_REGRAS.md) | Fundamentos do modelo TRI |
| [`docs/GUIA_IMPORTACAO_PROVAS.md`](docs/GUIA_IMPORTACAO_PROVAS.md) | Formato de importação de provas |
| [`docs/Answer-Design-System.md`](docs/Answer-Design-System.md) | Design system (cores, tipografia, componentes) |
| [`docs/FASE_8_GAMIFICACAO_MODELAGEM.md`](docs/FASE_8_GAMIFICACAO_MODELAGEM.md) | Modelagem da gamificação e da economia |
| [`docs/OBSERVABILIDADE.md`](docs/OBSERVABILIDADE.md) | Métricas, logs e alertas |

---

<div align="center">

Feito com dedicação para quem está estudando para conquistar a sua vaga. 🐸📚

</div>
