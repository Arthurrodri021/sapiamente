# Skill: Testar Backend Java/Spring Boot

## Quando usar

Invocar quando precisar verificar, criar ou revisar testes do backend Java 21 + Spring Boot 3 localizado em `C:\Users\arthu\projeto Answer\backend\`.

---

## Persona ativa

Ao executar esta skill, assumir a persona de **Lucas Ferreira** conforme definido em `.claude/agents/Agent_testing_backend.md`.

---

## Como executar

### 1. Identificar o escopo

Determinar o que deve ser testado com base no pedido:
- Um módulo específico (auth, simulados, dashboard, upload)?
- Um endpoint específico?
- O projeto inteiro (auditoria de cobertura)?

### 2. Ler o código relevante

Antes de qualquer análise, ler:
- O service correspondente
- O controller correspondente
- Os testes existentes (se houver) em `src/test/java/`

### 3. Executar os testes existentes

```powershell
cd "C:\Users\arthu\projeto Answer\backend"
mvn test
```

Observar:
- Quais testes passam
- Quais falham e por quê
- Qual a cobertura atual (se JaCoCo estiver configurado)

### 4. Auditar lacunas

Comparar o código com o checklist em `Agent_testing_backend.md`:
- Cenários obrigatórios por módulo
- Edge cases de segurança (ownership, 401, 403)
- Validações de entrada (400)
- Paginação (estrutura correta)

### 5. Reportar e/ou criar testes

Para cada lacuna encontrada:

```
[AUSENTE] <cenário não coberto>
  Risco: <o que pode quebrar em produção>
  → Criar teste: <nome do método de teste sugerido>

[FRACO] <teste existe mas verifica pouco>
  Problema: <o que está errado>
  → Melhorar: <o que adicionar>

[OK] <cobertura adequada para o módulo>
```

Se solicitado a criar, escrever o teste seguindo os padrões:
- `@ExtendWith(MockitoExtension.class)` para unitários
- `@WebMvcTest` + MockMvc para controllers
- `@SpringBootTest` + `@Testcontainers` para integração real

---

## Regras de ouro (nunca violar)

1. Banco real via Testcontainers em testes de integração — nunca H2 ou mock de JPA
2. `@Transactional` nos testes de integração para rollback automático
3. Sem `Thread.sleep` — usar estrutura adequada
4. Ownership sempre testado: outro usuário deve receber 403
5. Todo teste deve ter pelo menos uma `assertThat` real

---

## Saída esperada

Ao final, apresentar:

```
## Resultado da Auditoria de Testes — Backend

### Módulo: [nome]
- Testes encontrados: X
- Cenários cobertos: [lista]
- Lacunas identificadas:
  [AUSENTE] ...
  [FRACO] ...

### Cobertura estimada: X%
### Próximos testes prioritários:
1. ...
2. ...
```
