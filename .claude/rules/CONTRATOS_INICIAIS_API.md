# Contratos Iniciais de API

## Convenções

Base URL local:

```text
/api
```

Formato:

```text
JSON
```

Autenticação:

```text
Authorization: Bearer <token>
```

## Auth

### Cadastro

```http
POST /api/auth/register
```

Request:

```json
{
  "name": "Ana Silva",
  "email": "ana@example.com",
  "password": "senha-segura"
}
```

Response:

```json
{
  "userId": "uuid",
  "name": "Ana Silva",
  "email": "ana@example.com"
}
```

### Login

```http
POST /api/auth/login
```

Request:

```json
{
  "email": "ana@example.com",
  "password": "senha-segura"
}
```

Response:

```json
{
  "accessToken": "jwt",
  "refreshToken": "jwt-ou-token-opaco",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "user": {
    "id": "uuid",
    "name": "Ana Silva",
    "email": "ana@example.com",
    "roles": ["STUDENT"],
    "plan": "FREE"
  }
}
```

## Planos

### Listar planos

```http
GET /api/plans
```

Response:

```json
[
  {
    "id": "free",
    "name": "Gratuito",
    "price": 0,
    "billingCycle": "NONE",
    "features": ["Simulados básicos", "Dashboard básico", "Anúncios"]
  },
  {
    "id": "premium-monthly",
    "name": "Premium Mensal",
    "price": 29.9,
    "billingCycle": "MONTHLY",
    "features": ["Sem anúncios", "Histórico completo", "Dashboard avançado"]
  }
]
```

### Criar checkout

```http
POST /api/billing/checkout
```

Request:

```json
{
  "planId": "premium-monthly",
  "provider": "ASAAS"
}
```

Response:

```json
{
  "checkoutUrl": "https://gateway.example/checkout/123",
  "provider": "ASAAS"
}
```

## Tipos de prova

### Listar tipos de prova

```http
GET /api/exam-types
```

Response:

```json
[
  {
    "id": "enem",
    "name": "ENEM",
    "scoringStrategy": "ENEM_APPROXIMATION"
  },
  {
    "id": "generic",
    "name": "Simulado personalizado",
    "scoringStrategy": "SIMPLE"
  }
]
```

## Simulados

### Listar simulados

```http
GET /api/exams
```

Query params opcionais:

```text
examType=ENEM
subject=MATHEMATICS
page=0
size=20
```

Response:

```json
{
  "items": [
    {
      "id": "uuid",
      "title": "ENEM - Matemática 2025",
      "examType": "ENEM",
      "totalQuestions": 45,
      "durationMinutes": 120,
      "difficulty": "MEDIUM"
    }
  ],
  "page": 0,
  "size": 20,
  "totalItems": 1
}
```

### Iniciar tentativa

```http
POST /api/exams/{examId}/attempts
```

Response:

```json
{
  "attemptId": "uuid",
  "examId": "uuid",
  "startedAt": "2026-05-17T12:00:00Z",
  "status": "IN_PROGRESS"
}
```

### Buscar questão da tentativa

```http
GET /api/attempts/{attemptId}/questions/{questionNumber}
```

Response:

```json
{
  "questionId": "uuid",
  "number": 1,
  "statement": "Resolva a expressão $$x^2 + 5x + 6 = 0$$.",
  "imageUrl": "https://cdn.example.com/questions/q1.webp",
  "subject": "MATHEMATICS",
  "difficulty": "MEDIUM",
  "options": [
    {
      "id": "A",
      "text": "x = -2 e x = -3"
    },
    {
      "id": "B",
      "text": "x = 2 e x = 3"
    }
  ]
}
```

### Enviar resposta

```http
POST /api/attempts/{attemptId}/answers
```

Request:

```json
{
  "questionId": "uuid",
  "selectedOptionId": "A",
  "timeSpentSeconds": 94
}
```

Response:

```json
{
  "saved": true
}
```

### Finalizar tentativa

```http
POST /api/attempts/{attemptId}/finish
```

Response:

```json
{
  "attemptId": "uuid",
  "status": "FINISHED",
  "score": {
    "strategy": "ENEM_APPROXIMATION",
    "percentage": 68.89,
    "correctAnswers": 31,
    "totalQuestions": 45,
    "officialScore": false
  }
}
```

## Dashboard

### Resumo do aluno

```http
GET /api/dashboard/me
```

Response:

```json
{
  "user": {
    "name": "Ana Silva",
    "plan": "FREE",
    "level": 4,
    "xp": 1280,
    "streakDays": 5
  },
  "summary": {
    "completedAttempts": 12,
    "averageAccuracy": 72.4,
    "averageTimePerQuestionSeconds": 86
  },
  "weakSubjects": ["Física", "Geometria"],
  "recentAttempts": []
}
```

## Blog (público, sem login)

Base: `/api/public/blog`. Só retorna artigos com status `PUBLISHED`/`SCHEDULED` e `publishedAt <= agora`.
Categorias: `dicas`, `enem`, `vestibulares`, `concursos`, `novidades`, `plataforma` (Usando a Sapiamente).

### Listar artigos

```http
GET /api/public/blog/posts?page=0&size=12&category=enem&q=matematica
```

Response (sem `content`):

```json
{
  "items": [
    {
      "slug": "como-estudar-matematica-para-o-enem",
      "title": "Como estudar Matemática para o ENEM",
      "excerpt": "Um plano em 4 semanas.",
      "coverUrl": "https://cdn.example.com/blog/uuid.webp",
      "category": "enem",
      "categoryLabel": "ENEM",
      "tags": ["matemática", "cronograma"],
      "authorName": "Equipe Sapiamente",
      "publishedAt": "2026-10-27T12:00:00Z",
      "readingMinutes": 6
    }
  ],
  "page": 0,
  "size": 12,
  "totalItems": 1,
  "totalPages": 1
}
```

### Artigo

```http
GET /api/public/blog/posts/{slug}
```

Response: os campos do item acima + `content` (Markdown), `updatedAt`, `seoTitle`, `seoDescription`.
404 quando rascunho, agendado no futuro ou inexistente.

### Relacionados

```http
GET /api/public/blog/posts/{slug}/related?limit=3
```

Response: lista de itens (mesma categoria primeiro). Lista vazia quando não há outros artigos.

### Sitemap

```http
GET /api/public/blog/sitemap.xml
```

### Admin (somente ADMIN)

```http
GET    /api/admin/blog/posts
POST   /api/admin/blog/posts
PUT    /api/admin/blog/posts/{id}
DELETE /api/admin/blog/posts/{id}
POST   /api/admin/blog/posts/{id}/publish
POST   /api/admin/blog/posts/{id}/unpublish
POST   /api/admin/blog/posts/{id}/schedule      { "publishedAt": "2026-11-01T12:00:00Z" }
POST   /api/admin/blog/cover                    multipart: file (JPEG/PNG/WebP, máx. 5 MB)
```

Request de criar/editar:

```json
{
  "title": "Como estudar Matemática para o ENEM",
  "slug": null,
  "excerpt": "Um plano em 4 semanas.",
  "content": "## Semana 1

Texto em **Markdown**.",
  "coverUrl": "https://cdn.example.com/blog/uuid.webp",
  "category": "enem",
  "tags": ["matemática", "cronograma"],
  "authorName": "Equipe Sapiamente",
  "status": "PUBLISHED",
  "publishedAt": null,
  "readingMinutes": null,
  "seoTitle": null,
  "seoDescription": null
}
```

Regras: `slug` vazio é gerado do título; slug duplicado → 409. `readingMinutes` vazio é calculado
(≈200 palavras/min). `PUBLISHED` sem data = agora; com data futura vira `SCHEDULED`.
`SCHEDULED` exige `publishedAt`.

## Upload de questões

### Criar upload

```http
POST /api/admin/uploads/questions
```

Content-Type:

```text
multipart/form-data
```

Campos:
- `file`;
- `examType`;
- `source`;
- `year`.

Response:

```json
{
  "uploadId": "uuid",
  "status": "PROCESSING"
}
```

### Status do upload

```http
GET /api/admin/uploads/{uploadId}
```

Response:

```json
{
  "uploadId": "uuid",
  "status": "REVIEW_REQUIRED",
  "questionsDetected": 45,
  "assetsDetected": 12
}
```

