# Guia de Importação de Provas

> Atualizado em: 2026-06-15 (pós-Fase 7 — endpoint de import via Admin já existe e está ligado à tela `/admin/provas`).

Este documento descreve o fluxo completo para importar uma prova (ENEM, vestibular, concurso, etc.)
para o sistema — desde a obtenção da fonte original até o dado persistido no banco.

> **TL;DR do que mudou na Fase 7:** existe um endpoint real de import para admin —
> `POST /api/admin/provas` (multipart: arquivo `.json` ou `.pdf` + `images[]`) — com tela de upload
> e revisão em `/admin/provas`. O método de **INSERT SQL direto** (seção 5) continua válido como
> alternativa, mas a via recomendada agora é a **API/UI de admin** (seção 6).

---

## Visão Geral do Fluxo

```
Fonte (PDF / site)
       ↓
  Extração do conteúdo
       ↓
  Montagem do JSON intermediário
       ↓
  Import via Admin (POST /api/admin/provas)  ── ou ──  INSERT SQL direto
       ↓
  Prova nasce em DRAFT (invisível ao aluno)
       ↓
  Revisão no /admin/provas/{id}/revisar (com gabarito)
       ↓
  Publicação (PATCH status → PUBLISHED)
```

---

## 1. Estrutura do Banco que será preenchida

As tabelas envolvidas, na ordem de inserção:

```
exams            ← metadados da prova (nome, ano, tipo, dia, status, duration)
exam_tags        ← tags livres (ex: "ENEM", "Linguagens")
questions        ← enunciado de cada questão
question_tags    ← área/disciplina da questão
answers          ← alternativas A–E de cada questão (option/question_options no JPA)
prova_uploads    ← registro de cada upload feito pelo admin (auditoria + status)
```

### Schema resumido

```sql
-- exams
exam_id UUID PK, exam_code VARCHAR(100) UNIQUE, name, year, exam_type VARCHAR,
application_type, exam_day, duration, status VARCHAR(20)  -- DRAFT | PUBLISHED | SCHEDULED

-- questions
question_id UUID PK, exam_id FK, question_code VARCHAR(100) UNIQUE,
statement TEXT, option_text VARCHAR(100), language VARCHAR(20),     -- pt_br | en | es
question_type VARCHAR(20), difficulty VARCHAR(20), subject VARCHAR(100)  -- single | multiple

-- answers
answer_id UUID PK, question_id FK, label VARCHAR(10), statement TEXT,
is_correct BOOLEAN, position INTEGER

-- prova_uploads (Fase 7)
upload_id UUID PK, exam_id UUID NULL, file_name, file_type,           -- json | pdf
exam_name, questions_detected INT, images_detected INT,
status VARCHAR(20),                                                   -- DRAFT | PUBLISHED | SCHEDULED | REVIEW_REQUIRED
uploaded_by, error_message, created_at, updated_at
```

> **Mudança de tipo (V28):** `language` e `question_type` deixaram de ser ENUM nativo do Postgres
> e passaram a `VARCHAR` — a normalização é feita na aplicação (ver seção 6). `exams.status` e a
> tabela `prova_uploads` foram criados na **V26**; `exams.duration` na **V27**.

A convenção de `question_code` utilizada no sistema:

```
{EXAM_CODE}_{YEAR}_{MODALIDADE}_{DIA}_{NUMERO}[_{LINGUA}]

Exemplos:
  ENEM_2025_REG_D1_06           → questão 6, pt_br, Dia 1
  ENEM_2025_REG_D1_01_ING       → questão 1 em inglês
  ENEM_2025_REG_D1_01_ESP       → questão 1 em espanhol
```

> O import por API **não exige** `question_code` único do seu lado: se o `examCode` já existir, a
> prova é importada como **cópia** com um sufixo curto (ex.: `ENEM_2025-A1B2C3`) e os
> `question_code` recebem o mesmo sufixo. Questões sem código recebem `{EXAM_CODE}-Q{n}`.

---

## 2. Formato de Markup do Enunciado

O campo `statement` das questões usa tags proprietárias para preservar a formatação original.
A renderização é feita pelo `FormatTextPipe` no frontend (`shared/pipes/format-text.pipe.ts`).

| Tag | Significado | Exemplo |
|-----|-------------|---------|
| `\|t:t\|...\|t:l\|` | Parágrafo de texto | `\|t:t\|Texto do parágrafo.\|t:l\|` |
| `\|t:c\|...\|/t:c\|` | Bloco centralizado (poesias, citações) | `\|t:c\|Verso 1\|t:l\|Verso 2\|/t:c\|` |
| `\|t:titulo\|...\|/t:titulo\|` | Título do texto base | `\|t:titulo\|O Nome do Texto\|/t:titulo\|` |
| `\|t:legenda\|...\|/t:legenda\|` | Fonte/legenda após texto | `\|t:legenda\|Autor. Fonte, 2024.\|/t:legenda\|` |
| `\|t:i\|...\|/t:i\|` | Itálico | `\|t:i\|post its\|/t:i\|` |
| `\|t:l\|` | Quebra de linha | usado para separar parágrafos |
| `\|img\|arquivo.jpg\|/img\|` | Imagem (servida via CDN do Cloudflare R2) | `\|img\|ENEM_2025_REG_D1_05_ING.jpg\|/img\|` |

Fórmulas matemáticas usam MathJax 3 (LaTeX entre `$$...$$`), renderizado via `typesetPromise`.

A pergunta principal da questão sempre vem **depois** de `|t:l|` no final do enunciado, como texto livre sem tag.

### Exemplo de enunciado completo

```
|t:titulo|De próprio punho|/t:titulo|
|t:c|Subtítulo do texto|/t:c|
|t:l|
|t:t|Primeiro parágrafo do texto base.|t:l|
|t:t|Segundo parágrafo do texto base.|t:l|
|t:legenda|AUTOR. Fonte, ano (adaptado).|/t:legenda|
|t:l|
A pergunta da questão que o aluno deve responder
```

---

## 3. Formato JSON Intermediário

Tanto para o import via API quanto para os INSERTs SQL, o conteúdo da prova é representado
neste JSON (é exatamente o schema lido por `ImportExamRequest`):

```json
{
  "exam": {
    "examCode": "ENEM_2025",
    "name": "ENEM 2025 — Dia 1",
    "year": 2025,
    "examType": "ENEM",
    "examDay": 1,
    "durationMinutes": 330,
    "tags": ["ENEM", "ENEM 2025", "Linguagens", "Ciências Humanas"]
  },
  "questions": [
    {
      "questionCode": "ENEM_2025_REG_D1_01_ING",
      "language": "pt_br",
      "questionType": "single",
      "difficulty": "MEDIUM",
      "subject": "Linguagens, Códigos e suas Tecnologias",
      "optionText": "ingles",
      "tags": ["linguagens, codigos e suas tecnologias"],
      "statement": "|t:t|Texto do enunciado.|t:l||t:legenda|Fonte, 2024.|/t:legenda||t:l|A pergunta principal",
      "answers": [
        { "label": "A", "text": "Alternativa A", "correct": false },
        { "label": "B", "text": "Alternativa B", "correct": false },
        { "label": "C", "text": "Alternativa C", "correct": false },
        { "label": "D", "text": "Alternativa D", "correct": true },
        { "label": "E", "text": "Alternativa E", "correct": false }
      ]
    }
  ]
}
```

Campos efetivamente usados pelo import: `exam.{examCode, name, year, examType, examDay, durationMinutes, tags}`
e `questions[].{questionCode, language, questionType, difficulty, subject, optionText, tags, statement, answers}`.
Campos desconhecidos são **ignorados** (`@JsonIgnoreProperties(ignoreUnknown = true)`).

> **Atenção — `examType` controla a correção e o filtro da Roleta.** O valor de `examType` é gravado
> diretamente em `exams.exam_type` (default `CUSTOM` quando vazio). Para que a prova use a estratégia
> de correção ENEM (aproximação TRI) e apareça no filtro "Prova" da Roleta como ENEM, **`examType`
> deve ser a família** (`ENEM`, `FUVEST`, ...), **não** a modalidade de aplicação (`Regular`,
> `Digital`, `Reaplicação`). O `ImportExamRequest` atual **não** tem campo `applicationType`; se você
> precisa registrar a modalidade, coloque-a em `tags` ou no `name`. Importações antigas que gravaram a
> modalidade em `exam_type` foram corrigidas pela migration `V21__fix_enem_exam_type.sql`.

---

## 4. Como Obter o Conteúdo da Fonte

### 4A. Download de PDF (INEP, etc.)

O INEP disponibiliza as provas do ENEM em PDF em:
`https://www.gov.br/inep/pt-br/areas-de-atuacao/avaliacao-e-exames-educacionais/enem/provas-e-gabaritos`

**Ferramentas para extrair texto de PDF:**

```bash
# Python — pdfplumber (melhor para manter estrutura)
pip install pdfplumber

python - <<'EOF'
import pdfplumber
with pdfplumber.open("prova.pdf") as pdf:
    for page in pdf.pages:
        print(page.extract_text())
EOF

# Python — pymupdf (mais rápido)
pip install pymupdf
python -c "import fitz; doc=fitz.open('prova.pdf'); [print(p.get_text()) for p in doc]"
```

**Limitações do PDF:**
- Fórmulas matemáticas e imagens não são extraídas como texto
- A formatação de poemas e tabelas pode se perder
- Questões com figuras exigem extração manual da imagem e referência `|img|arquivo.jpg|/img|`

> **Import direto de PDF na API:** ao enviar um `.pdf` em `POST /api/admin/provas`, o sistema apenas
> registra o upload como **`REVIEW_REQUIRED`** (a extração automática de PDF **ainda não está
> implementada**). O conteúdo precisa ser estruturado em JSON manualmente e reenviado.

### 4B. Site com dados estruturados

Alguns sites já disponibilizam provas parseadas (Qconcursos, QEnem, Gabaritei, etc.).
Se o site tiver uma API pública ou dados em JSON, o mapeamento é direto para o formato intermediário acima.

Se o site exige scraping:
```python
import requests
from bs4 import BeautifulSoup

r = requests.get("https://site-da-prova.com/enem/2025")
soup = BeautifulSoup(r.text, "html.parser")
# extrair enunciado, alternativas e gabarito conforme estrutura do HTML
```

### 4C. Uso de IA para estruturar o conteúdo

A forma mais eficiente para transformar texto extraído do PDF em JSON é usar um modelo de linguagem.
Exemplo de prompt para Claude/GPT:

```
Você receberá o texto bruto de uma prova do ENEM extraído de PDF.
Transforme em JSON seguindo exatamente este schema:
{
  "exam": {
    "examCode": "ENEM_{ANO}", "name": "ENEM {ANO} — Dia {DIA}", "year": {ANO},
    "examType": "ENEM", "examDay": {DIA}, "durationMinutes": 330,
    "tags": ["ENEM", "ENEM {ANO}"]
  },
  "questions": [
    {
      "questionCode": "ENEM_{ANO}_REG_D{DIA}_{NUMERO}[_{LINGUA}]",
      "language": "pt_br",
      "questionType": "single",
      "difficulty": "MEDIUM",
      "subject": "<área conforme estrutura oficial do ENEM>",
      "optionText": "<ingles|espanhol|vazio>",
      "tags": ["<área>"],
      "statement": "<enunciado com markup |t:t|, |t:c|, |t:l|, |img|, etc.>",
      "answers": [
        { "label": "A", "text": "...", "correct": false },
        ...
      ]
    }
  ]
}

Regras de markup:
- Parágrafos de texto: |t:t|...|t:l|
- Poemas/citações centradas: |t:c|...|/t:c|
- Títulos: |t:titulo|...|/t:titulo|
- Legendas de fonte: |t:legenda|...|/t:legenda|
- Itálico: |t:i|...|/t:i|
- Imagens: substitua por |img|ENEM_{ANO}_REG_D{DIA}_{NUM}_{LINGUA}.jpg|/img|
- Áreas do ENEM Dia 1: Q1-45 = Linguagens, Q46-90 = Ciências Humanas
- examType deve ser "ENEM" (a família), não a modalidade

Texto da prova:
[COLE O TEXTO AQUI]
```

---

## 5. Método B — INSERTs SQL diretos (alternativa)

Com o JSON intermediário pronto, um script Python gera os INSERTs para execução direta no Neon.
Útil para cargas grandes/seed inicial; para o dia a dia, prefira o **Método A** (seção 6).

```python
import json, uuid

with open("prova.json") as f:
    data = json.load(f)

exam = data["exam"]
exam_id = str(uuid.uuid4())
print(f"-- Exam")
print(f"INSERT INTO exams(exam_id, exam_code, name, year, exam_type, exam_day, duration, status, created_at, updated_at) "
      f"VALUES ('{exam_id}', '{exam['examCode']}', '{exam['name']}', {exam['year']}, "
      f"'{exam['examType']}', {exam['examDay']}, {exam.get('durationMinutes', 'NULL')}, 'DRAFT', now(), now());")

for tag in exam.get("tags", []):
    print(f"INSERT INTO exam_tags(exam_id, tag) VALUES ('{exam_id}', '{tag}');")

for q in data["questions"]:
    q_id = str(uuid.uuid4())
    lang = q.get("language", "pt_br")
    opt  = q.get("optionText", "")
    stmt = q["statement"].replace("'", "''")  # escape SQL
    print(f"\n-- Question {q['questionCode']}")
    print(f"INSERT INTO questions(question_id, exam_id, question_code, statement, option_text, "
          f"language, question_type, difficulty, subject, created_at, updated_at) "
          f"VALUES ('{q_id}', '{exam_id}', '{q['questionCode']}', '{stmt}', "
          f"'{opt}', '{lang}', '{q['questionType']}', '{q['difficulty']}', "
          f"'{q.get('subject','')}', now(), now());")

    for tag in q.get("tags", []):
        print(f"INSERT INTO question_tags(question_id, tag) VALUES ('{q_id}', '{tag}');")

    for i, ans in enumerate(q["answers"]):
        a_id  = str(uuid.uuid4())
        label = ans["label"]
        text  = ans["text"].replace("'", "''")
        correct = "true" if ans["correct"] else "false"
        print(f"INSERT INTO answers(answer_id, question_id, label, statement, is_correct, position, created_at) "
              f"VALUES ('{a_id}', '{q_id}', '{label}', '{text}', {correct}, {i}, now());")
```

> **Atenção:** ao inserir direto via SQL, defina `exams.status` explicitamente. Use `'DRAFT'` para
> revisar antes, ou `'PUBLISHED'` para já ficar visível — `GET /api/exams` lista **apenas PUBLISHED**.

**Execução no Neon:**
```bash
# Gerar o arquivo
python gerar_inserts.py > inserts_enem_2025_d2.sql

# Executar via psql (use a connection string direta, não pooler)
psql "postgresql://USER:PASSWORD@ep-xxx.region.aws.neon.tech/DBNAME?sslmode=require" \
  -f inserts_enem_2025_d2.sql
```

O arquivo gerado segue o padrão do `db/import_inserts.sql` já existente no projeto.

---

## 6. Método A — Endpoint de API / Tela de Admin (Fase 7, **implementado**)

A área de admin (`/admin/provas`) já está ligada aos endpoints reais via `admin-provas.service.ts`.
Todas as rotas exigem role **ADMIN** (`@PreAuthorize("hasRole('ADMIN')")` + `SecurityConfig`).

### Endpoints

| Método | Rota | Descrição |
|--------|------|-----------|
| POST   | `/api/admin/provas` | Upload multipart (`file` = `.json` ou `.pdf` + `images[]` opcional). Limite **20 MB**. |
| GET    | `/api/admin/provas?status=` | Lista uploads (mais recentes primeiro; filtro opcional por status) |
| GET    | `/api/admin/provas/{provaId}` | Detalhe para revisão (questões **com gabarito**) |
| PATCH  | `/api/admin/provas/{provaId}/status` | Muda status: `DRAFT` \| `PUBLISHED` \| `SCHEDULED` |
| PUT    | `/api/admin/provas/{provaId}/questions/{questionId}` | Edita enunciado/dificuldade/disciplina/alternativas |

### Upload (`POST /api/admin/provas`)

```http
POST /api/admin/provas
Content-Type: multipart/form-data
Authorization: Bearer <admin-token>

file   = arquivo .json (schema da seção 3) OU .pdf
images = (opcional) arquivos de imagem referenciados no statement
```

Comportamento:
- **`.json`** → cria `exams` + `exam_tags` + `questions` + `question_tags` + `answers` em **`DRAFT`**
  (invisível ao aluno até publicar). Retorna avisos de qualidade.
- **`.pdf`** → registra `prova_uploads` em **`REVIEW_REQUIRED`** (extração manual; não automatizada).
- **Código duplicado** (`examCode` já existe) → importa como **cópia** com sufixo curto.
- **Normalização automática:**
  - `difficulty`: aceita `EASY/MEDIUM/HARD` ou `Fácil/Média/Difícil` → `EASY|MEDIUM|HARD` (default `MEDIUM`)
  - `language`: fora de `pt_br|en|es` → `pt_br`
  - `questionType`: fora de `single|multiple` → `single`
  - `examType` vazio → `CUSTOM`; `label` ausente → A, B, C... por posição

Response (`ProvaUploadResponse`):

```json
{
  "uploadId": "uuid",
  "examId": "uuid",
  "questionsDetected": 90,
  "imagesDetected": 12,
  "status": "DRAFT",
  "avisos": [
    "Questão 7 (ENEM_2025_REG_D1_07): sem enunciado.",
    "Questão 12: nenhuma alternativa marcada como correta."
  ]
}
```

> **Avisos de importação** (não bloqueiam): questão sem enunciado, sem alternativas, ou sem gabarito
> marcado. Use a tela de revisão para corrigir antes de publicar.

### Revisão e publicação

1. `GET /api/admin/provas/{id}` → carrega a prova com gabarito na tela `/admin/provas/{id}/revisar`.
2. `PUT /api/admin/provas/{id}/questions/{questionId}` → corrige enunciado, dificuldade, disciplina e
   alternativas. **Valida que há pelo menos uma alternativa correta** (gabarito obrigatório).
3. `PATCH /api/admin/provas/{id}/status` com `{ "status": "PUBLISHED" }` → publica (a prova passa a
   aparecer em `GET /api/exams`). `status` também propaga para `prova_uploads`.

### Exemplo via cURL

```bash
curl -X POST http://localhost:8080/api/admin/provas \
  -H "Authorization: Bearer $ADMIN_TOKEN" \
  -F "file=@enem_2025_d1.json;type=application/json" \
  -F "images=@ENEM_2025_REG_D1_05_ING.jpg"

curl -X PATCH http://localhost:8080/api/admin/provas/$EXAM_ID/status \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d '{"status":"PUBLISHED"}'
```

---

## 7. Tratamento de Imagens

Questões que contêm `|img|arquivo.jpg|/img|` no enunciado precisam ter a imagem disponível.

**Fluxo atual (Cloudflare R2):**
1. Upload da imagem via `POST /api/admin/provas/{id}/images` → o backend grava em `questions/<nome>` no R2 (`R2StorageService`, `modules/storage`) e registra em `question_assets`
2. O nome do arquivo deve corresponder exatamente ao que está no markup (ex: `ENEM_2025_REG_D1_05_ING.jpg`)
3. A leitura é **pública pela CDN do R2**: o frontend resolve por convenção via `ImageUrlService` (`${cdnBaseUrl}/questions/CODIGO.jpg`) — **sem** endpoint de proxy no backend
4. O componente de questão substitui `|img|código|/img|` pela URL da CDN

> Sem credenciais R2, o storage fica em **no-op** (nada é gravado) — questões sem imagem seguem funcionando.
> A antiga integração com Google Drive (`modules/images`, `GET /api/images/map`) foi **removida**.

---

## 8. Verificação Pós-Import

Após o import (API ou SQL), execute estas queries de validação no Neon:

```sql
-- 1. Confirmar contagem de questões por prova (e status)
SELECT e.exam_code, e.name, e.status, COUNT(q.question_id) AS total_questions
FROM exams e
LEFT JOIN questions q ON q.exam_id = e.exam_id
GROUP BY e.exam_id, e.exam_code, e.name, e.status
ORDER BY e.year DESC;

-- 2. Confirmar que todas as questões têm exatamente 5 alternativas
SELECT q.question_code, COUNT(a.answer_id) AS total_answers
FROM questions q
LEFT JOIN answers a ON a.question_id = q.question_id
GROUP BY q.question_id, q.question_code
HAVING COUNT(a.answer_id) != 5;
-- Deve retornar 0 linhas

-- 3. Confirmar que cada questão tem exatamente 1 alternativa correta
SELECT q.question_code, COUNT(*) AS correct_count
FROM questions q
JOIN answers a ON a.question_id = q.question_id
WHERE a.is_correct = true
GROUP BY q.question_id, q.question_code
HAVING COUNT(*) != 1;
-- Deve retornar 0 linhas

-- 4. Verificar subjects preenchidos
SELECT subject, COUNT(*) FROM questions
WHERE exam_id = (SELECT exam_id FROM exams WHERE exam_code = 'ENEM_2025')
GROUP BY subject;

-- 5. Verificar labels A–E (aplicados pela migration V11)
SELECT label, COUNT(*) FROM answers
JOIN questions ON questions.question_id = answers.question_id
JOIN exams ON exams.exam_id = questions.exam_id
WHERE exams.exam_code = 'ENEM_2025'
GROUP BY label ORDER BY label;

-- 6. Conferir que exam_type é a FAMÍLIA (ex.: ENEM) e não a modalidade (Regular/Digital)
SELECT exam_code, exam_type FROM exams ORDER BY year DESC;
```

> Pela API, os mesmos problemas aparecem como **avisos** no response do upload e na tela de revisão.

---

## 9. Checklist Completo de Import

```
[ ] 1. Baixar/obter o PDF ou fonte estruturada da prova
[ ] 2. Extrair texto (pdfplumber, scraping ou cópia manual)
[ ] 3. Estruturar conteúdo em JSON intermediário (seção 3)
[ ] 4. Conferir: examType = família (ENEM/FUVEST), não a modalidade
[ ] 5. Revisar: exatamente 1 alternativa correta por questão
[ ] 6. Revisar: subject preenchido para todas as questões
[ ] 7. Identificar questões com imagem e subir os .jpg no Drive (nome == código do markup)
[ ] 8. Importar:
        Método A → POST /api/admin/provas (arquivo .json) na tela /admin/provas
        Método B → gerar INSERTs (seção 5) e rodar no Neon
[ ] 9. Conferir os avisos de importação (Método A) ou as queries (seção 8)
[ ] 10. Revisar/corrigir questões em /admin/provas/{id}/revisar (Método A)
[ ] 11. Publicar: PATCH status → PUBLISHED (ou status='PUBLISHED' no SQL)
[ ] 12. Testar no frontend: listar a prova, iniciar tentativa, responder questão
[ ] 13. Verificar renderização de imagens e markup no simulado
```

---

## 10. Arquivos de Referência no Projeto

| Arquivo | Descrição |
|---------|-----------|
| `backend/.../modules/admin/AdminProvaController.java` | Endpoints `/api/admin/provas` (upload, listar, status, detalhe, editar) |
| `backend/.../modules/admin/AdminProvaService.java` | Lógica de import, normalização, avisos, cópia por código duplicado |
| `backend/.../modules/admin/dto/ImportExamRequest.java` | Schema JSON real de importação (`{exam, questions}`) |
| `backend/.../modules/admin/entity/ProvaUpload.java` | Registro/auditoria de uploads (status, contagens) |
| `frontend/.../modules/admin/admin-provas.service.ts` | Cliente HTTP da tela de provas |
| `frontend/.../modules/admin/pages/provas/` | Telas de upload e revisão (`/admin/provas`, `/admin/provas/:id/revisar`) |
| `frontend/.../shared/pipes/format-text.pipe.ts` | Renderização do markup (`\|t:..\|`, `\|img\|`) |
| `db/import_inserts.sql` | Exemplo real com ENEM 2025 Dia 1 (90 questões) |
| `backend/.../db/migration/V7__create_exams_questions_options.sql` | Schema base das tabelas |
| `backend/.../db/migration/V11__fix_answer_positions_and_labels.sql` | Normalização de labels/positions |
| `backend/.../db/migration/V13__populate_question_subjects.sql` | Update de subjects em lote |
| `backend/.../db/migration/V21__fix_enem_exam_type.sql` | Correção de `exam_type` (modalidade → família) |
| `backend/.../db/migration/V26__create_prova_uploads_and_exam_status.sql` | `exams.status` + tabela `prova_uploads` |
| `backend/.../db/migration/V27__add_duration_to_exams.sql` | Coluna `exams.duration` |
| `backend/.../db/migration/V28__convert_question_enums_to_varchar.sql` | `language`/`question_type` ENUM → VARCHAR |
| `backend/.../modules/storage/R2StorageService.java` | Armazenamento das imagens no Cloudflare R2 (S3-compatível) |

---

## 11. Pendências conhecidas

- **Extração automática de PDF** — hoje `.pdf` vira `REVIEW_REQUIRED` (estruturação manual em JSON).
- **Re-seed da FUVEST 2026** — a migration de dados original (`V22__import_fuvest_2026_fase1`) foi
  perdida no merge da branch admin; os dados seguem no banco, mas o seed precisa ser recriado a
  partir do JSON (via `POST /api/admin/provas` ou novo INSERT).
