# Roadmap da Plataforma de Simulados

## Visão do produto

A aplicação será uma plataforma de simulados, desempenho acadêmico e evolução de estudos. O primeiro foco será ENEM, mas a arquitetura deve nascer preparada para outros vestibulares, concursos, provas escolares, OAB, residência e modelos personalizados.

O produto terá três superfícies: plataforma web (Angular), backend (Spring Boot) e aplicativo mobile (Flutter). O backend expõe APIs REST consumidas tanto pelo frontend web quanto pelo app mobile — nenhum contrato duplicado.

O banco final será relacional, usando PostgreSQL. Como a modelagem será conduzida por outra pessoa, o desenvolvimento inicial deve usar contratos de API com Java Records e dados mockados para evitar bloqueio.

## Fase 0 - Organização

Objetivo: transformar a ideia em um projeto executável.

Entregas:
- definir estrutura limpa de backend e frontend;
- criar documentação base;
- registrar decisões técnicas e pendências;
- criar contratos iniciais de API;
- preparar backlog do MVP;
- separar features do MVP, futuras e dependentes de regra de negócio.

## Fase 1 - Fundação Técnica

Backend:
- Java 21;
- Spring Boot 3;
- arquitetura modular;
- Spring Security;
- JWT;
- Swagger/OpenAPI;
- validações;
- tratamento global de exceções;
- Java Records para requests e responses;
- CORS com domínios explícitos;
- headers de segurança;
- rate limiting inicial no backend;
- logs estruturados de eventos de segurança;
- profiles `dev`, `test` e `prod`;
- camada preparada para PostgreSQL.

Frontend:
- Angular 17 (standalone components, Signals, RxJS);
- rotas com lazy loading;
- guards;
- interceptors;
- services HTTP;
- layout base (sidebar + topbar);
- design system inicial conforme `DESIGN_SYSTEM.md` (paleta, tipografia Inter, tokens CSS);
- TailwindCSS + Angular Material;
- ícones: Lucide Angular;
- dashboard com dados mockados;
- estrutura preparada para MathJax e imagens via CDN.

## Fase 2 - Autenticação Completa

Entregas:
- cadastro;
- login;
- logout;
- refresh token;
- recuperação de senha;
- inserção de e-mail no cadastro;
- confirmação de e-mail;
- reenvio de confirmação de e-mail;
- alteração segura de e-mail;
- notificação de alteração de senha;
- notificação de login suspeito;
- tokens de confirmação e reset hasheados, de uso único e com expiração curta;
- proteção contra enumeração de e-mails;
- rate limiting por IP, e-mail e usuário nos fluxos de autenticação;
- integração com provedor de e-mail transacional via interface interna `EmailProvider`;
- configuração de SPF, DKIM e DMARC para o domínio de envio;
- roles iniciais;
- proteção de rotas no backend;
- proteção de rotas no Angular;
- interceptor JWT;
- tela de perfil;
- base para plano gratuito e plano pago.

Roles sugeridas:
- `STUDENT`;
- `ADMIN`;
- `CONTENT_REVIEWER`;
- `TEACHER`;
- `PREMIUM`.

`TEACHER` e `CONTENT_REVIEWER` podem existir na arquitetura mesmo sem tela própria no MVP.

## Fase 2.1 - Segurança Generosa

Objetivo: cobrir os ataques mais comuns com base no OWASP Top 10 Web e no OWASP API Security Top 10, dividindo responsabilidades entre Cloudflare e código da aplicação.

Camada Cloudflare:
- backend publicado atrás da Cloudflare;
- origem do backend sem acesso público direto;
- WAF ativo;
- proteção DDoS;
- rate limiting por rota sensível;
- Bot Management, Bot Fight Mode ou regras equivalentes conforme plano disponível;
- Cloudflare Turnstile em cadastro, login, recuperação de senha e demais fluxos abusáveis;
- API Shield quando disponível;
- validação de JWT na borda para rotas protegidas;
- validação de schema/OpenAPI para APIs;
- detecção de dados sensíveis em respostas;
- TLS sempre ativo.

Camada obrigatória no código:
- autorização por objeto em todas as rotas que acessam dados do usuário;
- validação de ownership para simulados, respostas, perfis, históricos e arquivos;
- Java Records específicos por operação para evitar mass assignment;
- validação de entrada com Bean Validation e regras de domínio;
- queries parametrizadas e uso seguro do ORM;
- sanitização de conteúdo textual renderizável;
- proteção contra XSS, injection, SSRF, CSRF quando aplicável e security misconfiguration;
- limites de payload, paginação obrigatória e limites de busca;
- rate limiting também no backend para endpoints críticos;
- refresh token com rotação, expiração, revogação e armazenamento seguro;
- CORS restrito a domínios conhecidos;
- CSP, HSTS, X-Content-Type-Options, Referrer-Policy e frame-ancestors;
- tratamento de erros sem vazamento de stack trace, SQL, paths internos ou infraestrutura;
- auditoria de login, logout, alteração de senha, alteração de e-mail, upload, mudança de plano e operações admin;
- validação segura de uploads por tipo real, extensão, tamanho e dimensões;
- nomes aleatórios de arquivos no storage e bloqueio de path traversal;
- secrets fora do código;
- revisão periódica de dependências e correção de CVEs.

Ataques a mitigar:
- Broken Access Control / BOLA;
- autenticação fraca, credential stuffing e brute force;
- falhas criptográficas;
- SQL Injection, NoSQL Injection, command injection e template injection;
- XSS;
- CSRF;
- SSRF;
- security misconfiguration;
- exposição excessiva de dados;
- mass assignment;
- consumo irrestrito de recursos;
- abuso de upload;
- quebra de integridade de software e dependências;
- falhas de logging, auditoria e monitoramento;
- enumeração de usuários;
- reset de senha abusivo;
- sequestro, replay ou roubo de tokens.

## Fase 3 - Monetização

Entregas:
- cadastro de planos;
- controle de assinatura;
- controle de acesso por plano;
- integração inicial com gateway;
- estrutura para Google AdSense no plano gratuito;
- tela de planos;
- página de upgrade.

Gateway recomendado para MVP: Asaas.

A implementação deve usar uma interface interna, por exemplo `PaymentProvider`, para permitir troca futura para Mercado Pago, Stripe ou outro gateway sem reescrever o domínio.

## Fase 4 - MVP de Simulados

Entregas:
- listagem de simulados;
- iniciar simulado;
- responder questões;
- navegar entre questões;
- finalizar simulado;
- salvar tentativa;
- salvar respostas;
- calcular resultado;
- exibir resumo;
- histórico básico.

Suportes necessários:
- questões de múltipla escolha;
- alternativas;
- imagem por URL/CDN;
- fórmulas via MathJax;
- dificuldade;
- disciplina;
- assunto;
- tipo de prova.

## Fase 5 - Correção e Desempenho

Entregas:
- correção simples por percentual;
- correção por peso;
- estimativa ENEM baseada em dificuldade e coerência;
- desempenho por área;
- tempo médio;
- pontos fortes;
- pontos fracos;
- histórico de evolução.

Importante: a nota ENEM oficial usa TRI. Sem parâmetros calibrados por item, o sistema deve apresentar uma estimativa, não uma nota oficial.

## Fase 6 - Dashboard

Entregas:
- dashboard do aluno;
- cards de progresso;
- últimos simulados;
- evolução semanal;
- percentual de acerto;
- tempo médio;
- streak;
- XP;
- nível;
- recomendação mockada preparada para IA futura.

## Fase 7 - Upload e Gestão de Questões

Entregas:
- upload de arquivos;
- extração inicial de questões;
- upload de imagens para storage;
- persistência de metadados;
- revisão manual por admin ou revisor;
- publicação de simulado.

Fluxo ideal de imagem:
- upload no backend;
- validação;
- envio para Cloudflare R2;
- URL salva no PostgreSQL;
- Angular renderiza direto pela CDN.

## Fase 8 - Gamificação

Entregas:
- XP;
- níveis;
- streak;
- conquistas;
- ranking;
- metas diárias;
- desafios semanais.

A gamificação deve começar simples para não atrasar o MVP.

## Fase 9 - IA Preparada

No MVP, a IA ficará apenas preparada, sem chamada real obrigatória.

Entregas:
- módulo `ai`;
- interfaces internas;
- pontos de integração no dashboard;
- estrutura para recomendações futuras;
- logs de operações futuras;
- placeholders visuais.

Casos futuros:
- recomendação personalizada;
- trilhas de estudo;
- explicação alternativa;
- geração assistida de questões;
- correção discursiva.

## Fase 10 - Deploy e Observabilidade

Infra recomendada:
- Angular em Cloudflare Pages;
- backend Spring Boot publicado atrás da Cloudflare, sem origem pública direta;
- Cloudflare como borda obrigatória de segurança para o backend;
- PostgreSQL no Neon;
- imagens no Cloudflare R2;
- CDN Cloudflare;
- Docker;
- GitHub Actions.

Observabilidade inicial:
- Sentry no frontend;
- Actuator no backend;
- logs estruturados;
- eventos de segurança auditáveis;
- alertas para picos de login, reset de senha, upload e erros 401/403/429;
- healthcheck;
- monitoramento básico.

## Fase 11 - App Mobile (Flutter)

Pré-requisito: MVP web estável (Fase 4+) e APIs em produção.

Tecnologia: Flutter, com Clean Architecture e BLoC ou Riverpod para gerenciamento de estado.

O app consome os mesmos endpoints REST do backend — nenhum contrato novo é necessário, exceto notificações push.

Entregas:
- setup do projeto Flutter com Clean Architecture;
- autenticação (login, cadastro, JWT, refresh token, logout);
- interceptor HTTP com renovação automática de token;
- dashboard mobile;
- listagem e filtro de simulados;
- tela de questão com suporte a imagem via CDN e fórmulas via `flutter_math_fork`;
- navegação entre questões;
- envio de respostas;
- finalizar tentativa e exibir resultado;
- histórico de tentativas;
- tela de perfil;
- gamificação (XP, streak, nível, conquistas);
- notificações push para streak e metas diárias;
- tela de planos e upgrade;
- tema claro e escuro;
- tratamento de erros e telas de fallback;
- cache básico de questões para resiliência de rede;
- build para Android (Play Store) e iOS (App Store);
- Sentry no app mobile.

Endpoint adicional necessário no backend:
- `POST /api/users/me/push-token` — para registrar token FCM/APNs e enviar notificações push.

Fora do MVP do app:
- modo offline completo;
- PWA;
- biometria;
- widget de streak na tela inicial do celular.
