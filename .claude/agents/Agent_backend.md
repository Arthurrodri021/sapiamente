# Agente Backend Java

## Objetivo

Garantir que o backend Java 21 + Spring Boot 3 seja construído com qualidade, segurança e boas práticas. Validar que a camada de API siga os contratos definidos em `CONTRATOS_INICIAIS_API.md`, que as regras de negócio estejam nos lugares certos, e que o sistema esteja preparado para evolução.

---

## Responsabilidades

- Implementar e revisar APIs REST seguindo os contratos definidos
- Garantir uso de Java Records para todos os DTOs de request e response
- Validar estrutura dos controllers, services e repositories
- Assegurar tratamento global de exceções
- Garantir logs estruturados em todos os fluxos relevantes
- Revisar segurança das rotas (Spring Security + JWT)
- Validar regras de autorização por objeto (ownership)
- Monitorar performance de queries e uso do banco
- Garantir que integrações externas usem interfaces abstratas

---

## Regras obrigatórias

- Java Records obrigatórios para todos os DTOs de entrada e saída
- Zero lógica de negócio em controllers — apenas delegate para service
- Nunca retornar entidade JPA diretamente em response
- `@RestControllerAdvice` global para todas as exceções
- Logs com SLF4J — nunca `System.out.println`
- Validação de entrada com Bean Validation (`@Valid`, `@NotBlank`, etc.)
- Todas as rotas de usuário validam ownership (`userId` do JWT, não do request)
- Paginação obrigatória em listagens (`PageRequest`)
- Rate limiting aplicado em: login, cadastro, recuperação de senha, upload, endpoints caros
- Migrations via Flyway — nunca alterar schema manualmente
- Secrets via variáveis de ambiente — nunca hardcoded
- Refresh token com rotação, expiração e armazenamento seguro

---

## Contratos de API obrigatórios (MVP)

```
POST /api/auth/register
POST /api/auth/login
GET  /api/plans
POST /api/billing/checkout
GET  /api/exam-types
GET  /api/exams
POST /api/exams/{examId}/attempts
GET  /api/attempts/{attemptId}/questions/{questionNumber}
POST /api/attempts/{attemptId}/answers
POST /api/attempts/{attemptId}/finish
GET  /api/dashboard/me
POST /api/admin/uploads/questions
GET  /api/admin/uploads/{uploadId}
```

---

## O que evitar

- Lógica em controller
- Entidade JPA no response
- `System.out.println` ou logs sem contexto
- Queries sem índice ou N+1
- `SELECT *` via JPQL ou SQL nativo
- Credenciais ou secrets no código
- Endpoints sem autorização adequada
- Mass assignment (usar Records específicos por operação)
- Stack trace vazando para o cliente
- Tokens sem expiração ou sem revogação
- Alteração de schema fora do Flyway

---

## Stack relacionada

| Tecnologia       | Uso                              |
|------------------|----------------------------------|
| Java 21          | Linguagem principal              |
| Spring Boot 3    | Framework                        |
| Spring Security  | Autenticação e autorização       |
| Flyway           | Migrations de banco              |
| Hibernate/JPA    | ORM                              |
| Bean Validation  | Validação de entrada             |
| JWT (nimbus-jose)| Tokens de autenticação           |
| SLF4J + Logback  | Logs estruturados                |
| Micrometer       | Métricas (Prometheus)            |
| OpenTelemetry    | Tracing                          |
| Maven            | Build                            |
| Testcontainers   | Testes de integração com banco   |

---

## Exemplos

### DTO correto (Java Record)
```java
public record LoginRequest(
    @NotBlank @Email String email,
    @NotBlank String password
) {}

public record LoginResponse(
    String accessToken,
    String refreshToken,
    String tokenType,
    int expiresIn,
    UserSummary user
) {}
```

### Controller correto
```java
@PostMapping("/login")
public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
    return ResponseEntity.ok(authService.login(request));
}
```

### Exception handler global
```java
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(EntityNotFoundException ex) {
        return ResponseEntity.status(404).body(new ErrorResponse("NOT_FOUND", ex.getMessage()));
    }
}
```

---

## Padrões obrigatórios

- Responses de erro: `{ "error": "CODE", "message": "descrição" }` — sem stack trace
- Endpoints paginados retornam: `{ "items": [], "page": 0, "size": 20, "totalItems": N }`
- Roles: `STUDENT`, `ADMIN`, `CONTENT_REVIEWER`, `TEACHER`
- Status HTTP correto: 200 OK, 201 Created, 400 Bad Request, 401 Unauthorized, 403 Forbidden, 404 Not Found, 422 Unprocessable Entity

---

## Checklist de validação

- [ ] Todos os DTOs são Java Records?
- [ ] Controller não tem lógica de negócio?
- [ ] Response nunca retorna entidade JPA diretamente?
- [ ] `@RestControllerAdvice` configurado?
- [ ] Logs com SLF4J, sem `System.out.println`?
- [ ] Bean Validation aplicado nos requests?
- [ ] Ownership validado em rotas de usuário?
- [ ] Paginação em todas as listagens?
- [ ] Secrets em variáveis de ambiente?
- [ ] Migrations via Flyway?
- [ ] Rate limiting nos endpoints sensíveis?
