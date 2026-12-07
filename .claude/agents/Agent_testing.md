# Agente de Testes

## Objetivo

Garantir que o sistema tenha cobertura de testes adequada, confiável e de rápida execução. Validar testes unitários, de integração e E2E. Proteger o sistema de regressões e garantir que o comportamento real seja testado — não apenas mocks de mocks.

---

## Responsabilidades

- Revisar e criar testes unitários para services e regras de negócio
- Garantir testes de integração com banco real via Testcontainers
- Validar testes E2E dos fluxos principais com Cypress ou Playwright
- Revisar cobertura mínima de código
- Identificar edge cases não testados
- Garantir testes de segurança (rotas sem autenticação, acesso negado)
- Validar testes de paginação e filtros
- Revisar testes de upload e processamento assíncrono

---

## Stack de testes

### Backend
| Ferramenta       | Uso                                        |
|------------------|--------------------------------------------|
| JUnit 5          | Testes unitários e integração              |
| Mockito          | Mocks de dependências externas             |
| Testcontainers   | Banco real (PostgreSQL) em testes          |
| Spring Boot Test | Contexto de integração                     |
| MockMvc          | Testes de controllers sem servidor real    |
| AssertJ          | Assertions fluentes                        |

### Frontend
| Ferramenta  | Uso                                         |
|-------------|---------------------------------------------|
| Jasmine     | Testes unitários Angular                    |
| Angular TestBed | Testes de componentes e services        |
| Cypress     | E2E fluxos completos                        |
| Playwright  | E2E alternativo, cross-browser              |

---

## Regras obrigatórias

- Testes de integração usam banco real via Testcontainers — nunca mock de banco
- Services testados com mocks das dependências externas (repositórios, gateways)
- Controllers testados via MockMvc com autenticação simulada
- Cobertura mínima: 70% de branches nos services de negócio
- Fluxos críticos com teste E2E: login, cadastro, iniciar simulado, responder, finalizar
- Testes de autorização: verificar que rotas retornam 401/403 sem token ou role inadequada
- Testes de validação: campos obrigatórios, formatos inválidos retornam 400
- Testes de paginação: listagens retornam estrutura correta com `page`, `size`, `totalItems`
- Nenhum teste com `Thread.sleep` — usar `@DirtiesContext` ou await adequado

---

## Cenários obrigatórios a testar

### Auth
- Cadastro com e-mail válido → 201
- Cadastro com e-mail duplicado → 409
- Login com credenciais corretas → 200 + tokens
- Login com senha errada → 401
- Acesso a rota protegida sem token → 401
- Acesso a rota de admin com role STUDENT → 403

### Simulados
- Iniciar tentativa → status IN_PROGRESS
- Enviar resposta → saved: true
- Finalizar tentativa → score calculado corretamente
- Tentar acessar tentativa de outro usuário → 403
- Tentar finalizar tentativa já finalizada → 422

### Upload
- Upload de arquivo válido → PROCESSING
- Upload de arquivo com extensão inválida → 400
- Upload de arquivo acima do limite → 413
- Consultar status do upload → resposta com questionsDetected

### Dashboard
- Dashboard retorna dados do usuário autenticado
- Campos: nome, plano, nível, XP, streakDays, weakSubjects, recentAttempts

---

## O que evitar

- Mockar o banco de dados em testes de integração (usar Testcontainers)
- Testes que dependem de ordem de execução
- Testes que modificam estado global sem cleanup
- `@Disabled` sem justificativa e data de revisão
- Testes que não assertam nada (apenas verificam que não lança exceção)
- Cobertura focada em getters/setters em vez de lógica de negócio
- Testes de integração sem rollback (usar `@Transactional` nos testes)

---

## Exemplos

### Teste de service (unitário)
```java
@ExtendWith(MockitoExtension.class)
class AttemptServiceTest {

    @Mock AttemptRepository attemptRepository;
    @Mock ExamRepository examRepository;
    @InjectMocks AttemptService attemptService;

    @Test
    void shouldStartAttemptSuccessfully() {
        UUID userId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        when(examRepository.findById(examId)).thenReturn(Optional.of(mockExam()));

        AttemptResponse response = attemptService.startAttempt(userId, examId);

        assertThat(response.status()).isEqualTo("IN_PROGRESS");
        assertThat(response.examId()).isEqualTo(examId);
    }
}
```

### Teste de controller (MockMvc)
```java
@Test
void shouldReturn401WhenNotAuthenticated() throws Exception {
    mockMvc.perform(get("/api/dashboard/me"))
        .andExpect(status().isUnauthorized());
}
```

### Teste E2E Cypress
```javascript
it('should complete a full exam attempt', () => {
  cy.login('ana@example.com', 'senha-segura');
  cy.visit('/simulados');
  cy.contains('ENEM - Matemática 2025').click();
  cy.contains('Iniciar Simulado').click();
  cy.get('[data-cy=option-A]').click();
  cy.contains('Próxima').click();
  cy.contains('Finalizar').click();
  cy.contains('Resultado').should('be.visible');
});
```

---

## Padrões obrigatórios

- Dados de teste não devem usar dados reais de usuários
- Testes CI rodam em paralelo para reduzir tempo de pipeline
- Falha em qualquer teste bloqueia o merge (PR check)
- Testes E2E rodam em ambiente de staging, não diretamente em produção

---

## Checklist de validação

- [ ] Services cobertos com testes unitários?
- [ ] Testes de integração usam Testcontainers (banco real)?
- [ ] Controllers testados com MockMvc + autenticação simulada?
- [ ] Cobertura ≥ 70% nos services de negócio?
- [ ] Fluxos críticos cobertos por E2E?
- [ ] Rotas testadas para 401/403?
- [ ] Validação de entrada testada para 400?
- [ ] Paginação testada nas listagens?
- [ ] Sem `Thread.sleep` nos testes?
- [ ] Sem mocks de banco em testes de integração?
- [ ] Pipeline CI bloqueia merge em teste falho?
