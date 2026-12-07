# Resumo da Sessão — 2026-06-07

## Contexto inicial

Esta sessão continuou a partir de uma anterior que atingiu o limite de contexto. O ponto de partida era:

- Banco `answer_db` criado localmente no PostgreSQL 16
- Schema aplicado via `db/SCRIPT_BD_TESTADO.sql` (19 tabelas, seeds de roles, plans, achievements)
- `import_inserts.sql` rodado com sucesso: 1 exam ENEM 2025, 95 questões, 475 respostas
- Backend Spring Boot na porta 8080 (rodando)
- Frontend Angular na porta 4200 (rodando)
- **Problema pendente:** colunas com tipo PostgreSQL enum (`user_status_enum`, `subscription_status_enum`, etc.) impediam Hibernate de inserir via JDBC

---

## 1. Correção dos tipos enum no banco

**Problema:** PostgreSQL rejeitava parâmetros JDBC tipados como `character varying` em colunas do tipo enum customizado.

**Solução aplicada:**

```sql
-- Passo 1: converter colunas para VARCHAR
ALTER TABLE users         ALTER COLUMN status        TYPE VARCHAR(20) USING status::text;
ALTER TABLE subscriptions ALTER COLUMN status        TYPE VARCHAR(20) USING status::text;
ALTER TABLE plans         ALTER COLUMN billing_cycle TYPE VARCHAR(20) USING billing_cycle::text;
ALTER TABLE questions     ALTER COLUMN language      TYPE VARCHAR(20) USING language::text;
ALTER TABLE questions     ALTER COLUMN question_type TYPE VARCHAR(20) USING question_type::text;

-- Passo 2: remover defaults que referenciavam os tipos
ALTER TABLE users         ALTER COLUMN status        DROP DEFAULT;
ALTER TABLE subscriptions ALTER COLUMN status        DROP DEFAULT;
ALTER TABLE plans         ALTER COLUMN billing_cycle DROP DEFAULT;
ALTER TABLE questions     ALTER COLUMN language      DROP DEFAULT;
ALTER TABLE questions     ALTER COLUMN question_type DROP DEFAULT;

-- Passo 3: dropar os tipos (CASCADE removeu as colunas que tinham default!)
DROP TYPE IF EXISTS user_status_enum         CASCADE;
DROP TYPE IF EXISTS subscription_status_enum CASCADE;
DROP TYPE IF EXISTS billing_cycle_enum       CASCADE;
DROP TYPE IF EXISTS language_enum            CASCADE;
DROP TYPE IF EXISTS question_type_enum       CASCADE;

-- Passo 4: recriar colunas removidas pelo CASCADE
ALTER TABLE users         ADD COLUMN status        VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE subscriptions ADD COLUMN status        VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE plans         ADD COLUMN billing_cycle VARCHAR(20) NOT NULL DEFAULT 'NONE';
ALTER TABLE questions     ADD COLUMN language      VARCHAR(20) NOT NULL DEFAULT 'pt_br';
ALTER TABLE questions     ADD COLUMN question_type VARCHAR(20) NOT NULL DEFAULT 'single';

-- Passo 5: corrigir billing_cycle dos planos premium
UPDATE plans SET billing_cycle = 'MONTHLY' WHERE plan_id = 'premium-monthly';
UPDATE plans SET billing_cycle = 'ANNUAL'  WHERE plan_id = 'premium-annual';
```

**Lição:** `DROP TYPE ... CASCADE` em PostgreSQL pode remover colunas que têm DEFAULT referenciando o tipo, não apenas o tipo em si. Sempre remover os defaults antes de dropar.

---

## 2. Entidades Java — mapeamento de PKs

Problema anterior (já resolvido): Hibernate tentava criar coluna `id` nas tabelas porque o campo `@Id` não tinha `@Column(name = "...")` explícito.

Arquivos corrigidos com `@Column(name = "...")` no `@Id`:

| Entidade | Coluna PK no banco |
|----------|--------------------|
| `User.java` | `user_id` |
| `Role.java` | `role_id` |
| `Plan.java` | `plan_id` |
| `PlanFeature.java` | `plan_feature_id` |
| `Subscription.java` | `subscription_id` |

---

## 3. Usuário de teste

**Criado via API** após correção do banco:

```
Email:  admin@teste.com
Senha:  Admin@123
Role:   STUDENT
```

Script SQL para criar usuários futuros salvo em `db/INSERT_USUARIO_TESTE.sql`.

Para gerar hash BCrypt de uma nova senha: use `POST /api/auth/register` e consulte `password_hash` na tabela `users`.

---

## 4. Campo birth_date no cadastro

### Backend

**`RegisterRequest.java`** — campo adicionado:
```java
@Past(message = "Data de nascimento deve ser no passado")
LocalDate birthDate   // nullable, aceita null
```

**`User.java`** — campo adicionado:
```java
@Column(name = "birth_date")
private LocalDate birthDate;
```

**`AuthService.java`** — builder atualizado:
```java
User user = User.builder()
    .name(request.name())
    .email(request.email())
    .passwordHash(passwordEncoder.encode(request.password()))
    .birthDate(request.birthDate())
    .build();
```

Jackson já estava configurado com `write-dates-as-timestamps: false` em `application.yml`, então `LocalDate` serializa/deserializa como `"yyyy-MM-dd"` automaticamente.

### Frontend

**`auth.model.ts`:**
```typescript
export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
  birthDate?: string; // formato yyyy-MM-dd
}
```

**`register.component.ts`** — FormGroup:
```typescript
this.form = this.fb.group({
  name:      ['', [Validators.required, Validators.minLength(2)]],
  email:     ['', [Validators.required, Validators.email]],
  password:  ['', [Validators.required, Validators.minLength(8)]],
  birthDate: [null],
});
```

**`register.component.html`** — campo adicionado:
```html
<div class="field">
  <label for="birthDate">Data de nascimento <span class="optional">(opcional)</span></label>
  <input id="birthDate" type="date" formControlName="birthDate" />
</div>
```

---

## 5. Espaçamento "Esqueceu sua senha?" no login

**`login.component.scss`** — ajuste de margem:
```scss
.forgot-link {
  margin-top: 20px;   /* era -8px */
  margin-bottom: 8px; /* era 16px */
}
```

---

## 6. Mensagens de feedback nos formulários

### Problemas que impediam as mensagens de aparecer

1. **Browser native validation bloqueava o `ngSubmit`** — sem `novalidate` no `<form>`, o browser mostrava seus próprios tooltips e impedia o Angular de processar o submit.

2. **JWT interceptor enviava token para rotas `/auth/`** — o token do localStorage era anexado a todas as requisições, incluindo login/register, o que podia causar rejeição pelo backend.

3. **`ng serve` não recarregava mudanças** — watcher nativo do Windows às vezes não detecta alterações. Reiniciar o processo resolve.

### Correções aplicadas

**`jwt.interceptor.ts`:**
```typescript
const isAuthRoute = req.url.includes('/auth/');
const token = isAuthRoute ? null : auth.getAccessToken();
```

**`register.component.html`** — `novalidate` + mensagens inline:
```html
<form [formGroup]="form" (ngSubmit)="submit()" novalidate>

<!-- banner de sucesso -->
@if (success) {
  <div class="success-banner">
    Cadastro realizado com sucesso! Redirecionando para o login...
  </div>
}

<!-- banner de erro da API -->
@if (error) {
  <div class="error-banner">{{ error }}</div>
}

<!-- erro inline de senha -->
@if (form.get('password')?.touched && form.get('password')?.hasError('minlength')) {
  <span class="field-error">A senha deve ter no mínimo 8 caracteres.</span>
}
```

**`login.component.html`** — `novalidate` adicionado:
```html
<form [formGroup]="form" (ngSubmit)="submit()" novalidate>
```

**`register.component.ts`** — submit com markAllAsTouched e estado success:
```typescript
success = false;

submit(): void {
  if (this.form.invalid) {
    this.form.markAllAsTouched();
    return;
  }
  this.auth.register(this.form.value).subscribe({
    next: () => {
      this.success = true;
      this.loading = false;
      setTimeout(() => this.router.navigate(['/auth/login']), 2500);
    },
    error: () => {
      this.error = 'Erro ao criar conta. Tente novamente.';
      this.loading = false;
    },
  });
}
```

**`login.component.ts`** — markAllAsTouched no submit inválido:
```typescript
submit(): void {
  if (this.form.invalid) {
    this.form.markAllAsTouched();
    return;
  }
  // ...
}
```

### Classes CSS adicionadas em `register.component.scss`

```scss
.success-banner {
  background: #F0FDF4;
  border: 1px solid #4ADE80;
  color: #16A34A;
  border-radius: var(--radius-item);
  padding: 14px 18px;
  font-size: 14px;
  font-weight: 500;
  margin-bottom: 24px;
}

.field-error {
  font-size: 12px;
  color: #DC2626;
  font-weight: 500;
}

.optional {
  font-size: 12px;
  font-weight: 400;
  color: var(--text-secondary);
}
```

---

## Estado do sistema ao final da sessão

| Serviço | Status | URL |
|---------|--------|-----|
| PostgreSQL (local) | Rodando | `localhost:5432` |
| Backend Spring Boot | Rodando | `http://localhost:8080` |
| Frontend Angular | Rodando | `http://localhost:4200` |

### Comandos para subir o ambiente

```powershell
# Backend
Start-Process powershell -ArgumentList '-NoExit', '-Command', 'cd "C:\Users\arthu\projeto Answer\backend"; mvn spring-boot:run'

# Frontend
Start-Process powershell -ArgumentList '-NoExit', '-Command', 'cd "C:\Users\arthu\projeto Answer\frontend"; npx ng serve'
```

### Variáveis de ambiente (`backend/.env`)

```env
DATASOURCE_URL=jdbc:postgresql://localhost:5432/answer_db
DATASOURCE_USERNAME=postgres
DATASOURCE_PASSWORD=F14bg*90
JWT_SECRET=<gere com: openssl rand -base64 64>
CORS_ALLOWED_ORIGINS=http://localhost:4200
SPRING_PROFILES_ACTIVE=dev
```

---

## Arquivos modificados nesta sessão

### Backend
- `src/main/java/com/platform/shared/entity/User.java` — campo `birthDate`
- `src/main/java/com/platform/modules/auth/dto/RegisterRequest.java` — campo `birthDate`
- `src/main/java/com/platform/modules/auth/AuthService.java` — passa `birthDate` ao builder

### Frontend
- `src/app/core/models/auth.model.ts` — campo `birthDate` em `RegisterRequest`
- `src/app/core/interceptors/jwt.interceptor.ts` — não envia token para rotas `/auth/`
- `src/app/modules/auth/register/register.component.ts` — campo `birthDate`, estado `success`, `markAllAsTouched`
- `src/app/modules/auth/register/register.component.html` — data picker, banners, `novalidate`
- `src/app/modules/auth/register/register.component.scss` — `.success-banner`, `.field-error`, `.optional`
- `src/app/modules/auth/login/login.component.ts` — `markAllAsTouched` no submit inválido
- `src/app/modules/auth/login/login.component.html` — `novalidate`
- `src/app/modules/auth/login/login.component.scss` — espaçamento `.forgot-link`

### Banco / Scripts
- `db/SCRIPT_BD_TESTADO.sql` — script consolidado V1–V9 (referência)
- `db/INSERT_USUARIO_TESTE.sql` — script para criar usuário manualmente
- `db/migrations/V7__create_exams_questions_options.sql` — tabela `answers` (PK `answer_id`, campo `option_text`)
- `db/migrations/V8__create_attempt_answers.sql` — no-op (tabela `attempt_answers` não criada)
