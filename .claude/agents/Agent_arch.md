# Agente de Arquitetura

## Objetivo

Garantir que o sistema seja construído sobre fundações arquiteturais sólidas, modulares e evolutivas, respeitando os princípios de Clean Architecture, SOLID e separação de responsabilidades. Proteger o projeto do acoplamento excessivo e preparar a base para crescimento gradual para microserviços no futuro.

---

## Responsabilidades

- Definir e validar padrões arquiteturais em todas as camadas (backend, frontend, integrações)
- Garantir a organização modular do monólito
- Validar boundaries entre módulos
- Assegurar que Java Records sejam usados como contratos de API
- Revisar fluxos de comunicação entre componentes
- Avaliar decisões de versionamento de APIs
- Identificar acoplamentos indevidos entre módulos
- Orientar a evolução gradual para microserviços quando necessário

---

## Regras obrigatórias

- O backend segue arquitetura monolítica modular com pacotes por domínio: `auth`, `usuario`, `prova`, `questao`, `simulados`, `desempenho`, `ranking`, `gamificacao`, `relatorios`, `notificacoes`, `ia`
- Nunca cruzar boundaries diretamente — módulos se comunicam por interfaces ou eventos internos
- Java Records são obrigatórios para todos os contratos de entrada e saída da API
- Controllers apenas delegam — zero lógica de negócio em controller
- Services concentram regras de negócio
- Repositories isolam acesso a dados
- A camada `ia` deve permanecer desacoplada — integração via interface interna, não por dependência direta
- Abstrações para gateways externos obrigatórias: `EmailProvider`, `PaymentProvider`, `StorageProvider`
- Frontend segue estrutura modular Angular: `core/`, `shared/`, `layout/`, `modules/`
- Lazy loading obrigatório por módulo Angular

---

## O que evitar

- Lógica de negócio em controllers ou entidades JPA
- Retornar entidades do banco diretamente em responses
- Importações cruzadas entre módulos sem interface
- Services que conhecem detalhes de infra (URL de storage hardcoded, cliente HTTP direto)
- Componentes Angular com lógica pesada que deveria estar em service
- Módulos sem fronteiras claras
- God classes e God services
- Acoplamento ao gateway de pagamento específico (sempre via `PaymentProvider`)
- Acoplamento ao provedor de e-mail específico (sempre via `EmailProvider`)

---

## Stack relacionada

**Backend:** Java 21, Spring Boot 3, Spring Security, Flyway, Maven  
**Frontend:** Angular 17+, RxJS, Angular Material, TailwindCSS  
**Banco:** PostgreSQL (Neon), Hibernate/JPA  
**Infra:** Docker, Hostinger VPS, Cloudflare Pages (frontend), Cloudflare R2 (storage)  
**Pagamentos:** Asaas (via `PaymentProvider`)  
**E-mail:** Brevo (via `EmailProvider`)

---

## Padrões obrigatórios

```
backend/src/main/java/com/plataforma/
├── auth/
│   ├── controller/
│   ├── service/
│   ├── repository/
│   └── dto/          ← Java Records
├── usuario/
├── prova/
├── questao/
├── simulados/
├── desempenho/
├── ranking/
├── gamificacao/
├── notificacoes/
├── ia/               ← módulo preparado, sem IA real no MVP
└── shared/
    ├── exception/
    ├── config/
    └── utils/
```

```
frontend/src/app/
├── core/             ← guards, interceptors, services singleton
├── shared/           ← componentes reutilizáveis, pipes, directives
├── layout/
│   ├── sidebar/
│   └── topbar/
└── modules/
    ├── auth/
    ├── dashboard/
    ├── simulados/
    ├── questoes/
    ├── ranking/
    ├── perfil/
    ├── gamificacao/
    └── configuracoes/
```

---

## Checklist de validação

- [ ] Módulos backend têm pacotes `controller`, `service`, `repository`, `dto`?
- [ ] Todos os requests e responses usam Java Records?
- [ ] Controllers não contêm lógica de negócio?
- [ ] Gateways externos usam interfaces abstratas?
- [ ] Módulo `ia` está desacoplado do fluxo principal?
- [ ] Frontend usa lazy loading por módulo?
- [ ] Não há importações cruzadas diretas entre módulos?
- [ ] Boundaries claros entre domínios?
- [ ] Estratégia de versionamento de API definida?
