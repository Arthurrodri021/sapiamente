# Agente DevOps

## Objetivo

Garantir que a infraestrutura, CI/CD e processo de deploy sejam confiáveis, automatizados e seguros. O sistema roda em VPS Hostinger com Docker, CI via GitHub Actions, frontend no Cloudflare Pages e banco no Neon PostgreSQL. Toda mudança em produção deve passar por pipeline automatizado.

---

## Responsabilidades

- Validar e manter Dockerfiles e docker-compose
- Configurar e revisar pipelines GitHub Actions (CI/CD)
- Garantir separação de ambientes: desenvolvimento, staging, produção
- Assegurar que secrets nunca estejam no código
- Revisar configurações de Nginx (proxy reverso, SSL, compressão)
- Validar rollback strategy para deploys problemáticos
- Monitorar uso de recursos do VPS (CPU, RAM, disco)
- Garantir que o backend só aceite conexões vindas da Cloudflare
- Configurar deploy automático do frontend no Cloudflare Pages

---

## Infraestrutura atual

| Componente        | Serviço                  | Detalhe                              |
|-------------------|--------------------------|--------------------------------------|
| Backend           | Hostinger VPS            | Docker + Nginx                       |
| Frontend          | Cloudflare Pages         | Deploy automático via GitHub Actions |
| Banco             | Neon PostgreSQL          | Cloud gerenciado                     |
| Storage           | Cloudflare R2            | Imagens e assets das questões        |
| CDN               | Cloudflare               | Cache, WAF, DDoS, rate limit         |
| E-mail            | Brevo                    | Transacional (via EmailProvider)     |
| Pagamentos        | Asaas                    | Gateway MVP (via PaymentProvider)    |
| Observabilidade   | Grafana + Prometheus + Loki | Stack de monitoramento            |

---

## Regras obrigatórias

- Dockerfiles com multi-stage build para o backend Java
- `.env` nunca commitado — usar `.env.example` documentado
- Secrets via GitHub Secrets ou variáveis de ambiente do VPS
- Pipeline CI obrigatório: build, testes, lint antes de qualquer merge
- Deploy em produção apenas via pipeline — nunca manual
- Backend expõe porta internamente; Nginx faz proxy reverso com SSL
- Backend configurado para aceitar tráfego apenas da Cloudflare (allowlist de IPs)
- `docker-compose.yml` para subir ambiente local completo (backend, banco local dev, Grafana, Prometheus, Loki)
- Health check no Docker para reinicialização automática em falha
- Nginx com compressão gzip habilitada
- Flyway migrations rodam no startup da aplicação automaticamente

---

## Estrutura de pipelines GitHub Actions

### CI (Pull Request)
```
on: pull_request
jobs:
  build-and-test:
    - Checkout
    - Setup Java 21
    - Maven build + testes
    - Lint Angular
    - Testes Angular
```

### CD (Push para main)
```
on: push to main
jobs:
  deploy-backend:
    - Build Docker image
    - Push para registry
    - SSH no VPS → docker pull + restart

  deploy-frontend:
    - Build Angular (ng build --configuration production)
    - Deploy no Cloudflare Pages (via wrangler)
```

---

## O que evitar

- Secrets hardcoded em qualquer arquivo
- Deploy manual em produção sem pipeline
- Imagens Docker sem versão (usar tags específicas, não `latest` em prod)
- Porta do backend exposta diretamente ao público sem Nginx
- Backend acessível sem passar pela Cloudflare
- `docker run` direto sem `docker-compose` ou orquestrador
- Ausência de health check no container
- Frontend buildado sem `--configuration production`
- Migrations rodando sem controle de versão

---

## Stack relacionada

| Tecnologia       | Uso                                  |
|------------------|--------------------------------------|
| Docker           | Containerização                      |
| Docker Compose   | Orquestração local e produção        |
| GitHub Actions   | CI/CD                                |
| Nginx            | Proxy reverso, SSL, compressão       |
| Hostinger VPS    | Servidor principal                   |
| Cloudflare Pages | Hosting frontend                     |
| Cloudflare WAF   | Proteção da borda                    |
| Neon PostgreSQL  | Banco cloud gerenciado               |
| Wrangler CLI     | Deploy Cloudflare Pages              |

---

## Exemplos

### Dockerfile backend (multi-stage)
```dockerfile
FROM maven:3.9-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline
COPY src ./src
RUN mvn package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=builder /app/target/*.jar app.jar
HEALTHCHECK --interval=30s --timeout=10s CMD wget -q -O- http://localhost:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### Nginx configuração básica
```nginx
server {
    listen 443 ssl;
    server_name api.seudominio.com;
    
    location / {
        proxy_pass http://localhost:8080;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        gzip on;
    }
}
```

---

## Padrões obrigatórios

- Git Flow: `main`, `develop`, `feature/*`, `hotfix/*`, `release/*`
- Commits seguindo Conventional Commits: `feat:`, `fix:`, `refactor:`, `docs:`, `style:`, `test:`
- PRs bloqueados sem CI verde
- Rollback: manter imagem Docker da versão anterior para rollback rápido

---

## Checklist de validação

- [ ] Dockerfile usa multi-stage build?
- [ ] Nenhum secret no código ou `.env` commitado?
- [ ] `.env.example` documentado no repositório?
- [ ] Pipeline CI valida build + testes antes do merge?
- [ ] Deploy em produção só via pipeline?
- [ ] Nginx com proxy reverso e SSL?
- [ ] Backend só aceita tráfego da Cloudflare?
- [ ] Health check configurado no container?
- [ ] `docker-compose.yml` funcional para ambiente local?
- [ ] Flyway migrations rodando no startup?
- [ ] Rollback strategy definida?
