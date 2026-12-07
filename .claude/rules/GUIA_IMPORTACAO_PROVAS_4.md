# Guia de Importação de Provas

> Atualizado em: 2026-06-24 (revisão de markup: tag `|math|`, markup em alternativas, regras de fidelidade,
> campo `comment` por alternativa e texto compartilhado por grupo de questões; pós-Fase 7 — endpoint de
> import via Admin já existe e está ligado à tela `/admin/provas`).
> **Correções 2026-06-24:** `answers.comment` é a migration **V43** (não V29); imagens já são armazenadas no
> **Cloudflare R2** (seção 7 — não mais "só Drive"); §6 atualizada com os endpoints de imagens/CRUD de prova.

Este documento descreve o fluxo completo para importar uma prova (ENEM, vestibular, concurso, etc.)
para o sistema — desde a obtenção da fonte original até o dado persistido no banco.

> **TL;DR do que mudou na Fase 7:** existe um endpoint real de import para admin —
> `POST /api/admin/provas` (multipart: arquivo `.json` ou `.pdf` + `images[]`) — com tela de upload
> e revisão em `/admin/provas`. O método de **INSERT SQL direto** (seção 5) continua válido como
> alternativa, mas a via recomendada agora é a **API/UI de admin** (seção 6).

> **Revisão de markup e conteúdo (esta versão):**
> - **Imagens só por referência** `|img|`: proibido descrever a imagem ou transcrever o texto contido
>   nela no `statement`/alternativas (regra detalhada na seção 2 — "Regras de fidelidade ao original").
> - **Legendas de figura** (créditos impressos na própria imagem) não são transcritas; a **fonte do
>   texto corrido** é mantida e posicionada onde aparece no original (seção 2).
> - **Formatação de quebras** (seção 2): título seguido de `|t:l|`; rótulos "TEXTO I/II" em linha
>   própria, separados do título da obra; itens de lista um por linha.
> - Tag `|math|...|/math|` para fórmula, fração, expoente, fórmula química, unidade composta e equação em
>   LaTeX (seção 2).
> - Markup vale para o **enunciado e as alternativas** (`answers[].text`), não só o enunciado (seções 2 e 3).
> - Regras de **fidelidade ao original** (transcrição sem devaneios) (seções 2 e 4C).
> - Novo campo **`comment`** por alternativa (coluna `answers.comment`, V43): explica a correta e cada
>   distrator com tom de professor de cursinho (seções 1, 3, 4D, 5). O comentário deve ser **detalhado**
>   — uma mini-resolução de 3 a 5 frases por alternativa (em exatas, mostre a conta; em humanas, ancore
>   no texto), e não uma frase solta (seção 4D).
> - **Texto compartilhado** por grupo de questões deve ser repetido em cada questão do grupo (seção 2).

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
is_correct BOOLEAN, position INTEGER, comment TEXT  -- comment = explicação didática da alternativa

-- prova_uploads (Fase 7)
upload_id UUID PK, exam_id UUID NULL, file_name, file_type,           -- json | pdf
exam_name, questions_detected INT, images_detected INT,
status VARCHAR(20),                                                   -- DRAFT | PUBLISHED | SCHEDULED | REVIEW_REQUIRED
uploaded_by, error_message, created_at, updated_at
```

> **Mudança de tipo (V28):** `language` e `question_type` deixaram de ser ENUM nativo do Postgres
> e passaram a `VARCHAR` — a normalização é feita na aplicação (ver seção 6). `exams.status` e a
> tabela `prova_uploads` foram criados na **V26**; `exams.duration` na **V27**. A coluna
> `answers.comment` (explicação didática por alternativa, ver seções 3 e 4D) foi criada na **V43**.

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

## 2. Formato de Markup do Enunciado e das Alternativas

As tags de markup proprietárias preservam a formatação original do conteúdo. Elas valem **tanto para o
enunciado quanto para as alternativas**:

- `questions[].statement` — enunciado da questão.
- `answers[].text` — texto de cada alternativa (gravado em `answers.statement`).

A renderização é feita pelo mesmo `FormatTextPipe` no frontend (`shared/pipes/format-text.pipe.ts`),
aplicado aos dois campos. Ou seja: uma alternativa pode conter itálico, imagem, fórmula `|math|` etc.,
exatamente como o enunciado.

| Tag | Significado | Exemplo |
|-----|-------------|---------|
| `\|t:t\|...\|t:l\|` | Parágrafo de texto | `\|t:t\|Texto do parágrafo.\|t:l\|` |
| `\|t:c\|...\|/t:c\|` | Bloco centralizado (poesias, citações) | `\|t:c\|Verso 1\|t:l\|Verso 2\|/t:c\|` |
| `\|t:titulo\|...\|/t:titulo\|` | Título do texto base | `\|t:titulo\|O Nome do Texto\|/t:titulo\|` |
| `\|t:legenda\|...\|/t:legenda\|` | Fonte/legenda após texto | `\|t:legenda\|Autor. Fonte, 2024.\|/t:legenda\|` |
| `\|t:i\|...\|/t:i\|` | Itálico | `\|t:i\|post its\|/t:i\|` |
| `\|t:l\|` | Quebra de linha | usado para separar parágrafos |
| `\|math\|...\|/math\|` | Fórmula, fração, expoente, fórmula química, unidade composta ou equação em LaTeX | `\|math\|E = mc^2\|/math\|` |
| `\|img\|arquivo.jpg\|/img\|` | Imagem — **só a referência**, nunca descrição/transcrição do que ela mostra (ver "Regras de fidelidade") | `\|img\|ENEM_2025_REG_D1_05_ING.jpg\|/img\|` |

### Tag `|math|` — conteúdo matemático e químico em LaTeX

Toda fórmula, fração, expoente, fórmula química, unidade composta ou equação deve ser encapsulada na tag
`|math|...|/math|`, com o conteúdo **escrito em LaTeX**. O `FormatTextPipe` converte o trecho para
`$$...$$` e a renderização é feita por MathJax 3 (`typesetPromise`). A tag vale igualmente no enunciado e
nas alternativas, e pode aparecer no meio de um parágrafo (inline) ou isolada.

| Tipo de conteúdo | Original | Markup com `\|math\|` |
|------------------|----------|------------------------|
| Fórmula | E = mc² | `\|math\|E = mc^2\|/math\|` |
| Fração | ½ | `\|math\|\frac{1}{2}\|/math\|` |
| Expoente | x² | `\|math\|x^{2}\|/math\|` |
| Fórmula química | H₂SO₄ | `\|math\|\mathrm{H_2SO_4}\|/math\|` |
| Unidade composta | m/s² | `\|math\|\mathrm{m/s^2}\|/math\|` |
| Equação | 2x + 3 = 7 | `\|math\|2x + 3 = 7\|/math\|` |

> **LaTeX, não Unicode.** Não use caracteres especiais (½, x², H₂O) direto no texto: converta-os para
> LaTeX dentro de `|math|`. Para fórmulas químicas e unidades, envolva em `\mathrm{...}` para manter o
> texto em fonte reta (não itálica). Subscrito = `_`, sobrescrito = `^`, fração = `\frac{a}{b}`.

### Regras de fidelidade ao original

A conversão deve ser **fiel ao conteúdo original, sem devaneios**. O `statement` e o `answers[].text`
contêm **apenas** texto que aparece como texto na fonte; tudo o que for visual entra **somente** como
referência `|img|...|/img|`.

- **Transcreva, não reescreva.** Copie o texto exatamente como aparece na fonte — mesma ortografia,
  acentuação, pontuação, maiúsculas/minúsculas e ordem das alternativas. Não corrija, não atualize, não
  resuma e não reescreva o original.
- **Não acrescente conteúdo.** Não invente, complete nem infira dados, números, nomes, fontes,
  alternativas ou trechos que não estejam na fonte. Markup é só formatação: nunca adiciona nem remove
  informação.
- **Imagens: referencie, não descreva.** Para qualquer elemento visual (foto, charge, tirinha, cartaz,
  capa, pintura, mapa, gráfico, infográfico, esquema, diagrama, figura), insira **apenas** a tag
  `|img|CODIGO.jpg|/img|`. A imagem é renderizada pelo front a partir do arquivo (seção 7), então:
  - **Não** escreva parágrafos do tipo "Imagem de…", "Charge:…", "Na figura…", "O gráfico mostra…",
    "Cartaz com…" descrevendo, narrando ou interpretando o que se vê. Isso é conteúdo inventado.
  - **Não** transcreva o texto que está *dentro* da imagem (balões de fala, rótulos de gráfico, dados e
    **prosa explicativa de infográfico ou texto ilustrado**, dizeres de cartaz, inscrições). Mesmo quando
    parece texto corrido, se está dentro da arte/diagramação da figura, pertence à imagem e chega ao
    aluno por ela — não vai para o `statement`.
  - **Só transcreva** o que a fonte apresenta como texto corrido fora da imagem: enunciado, pergunta,
    parágrafos de apoio, título (`|t:titulo|`) e a legenda/crédito (`|t:legenda|`) — estes são texto real
    do PDF e devem ser mantidos.
  - Regra prática: se a informação só existe porque você *olhou* a imagem, ela **não** vai para o
    `statement`. Se está impressa como texto na página, vai.
- **Legendas de figura ≠ fonte do texto.** Distinga dois tipos de crédito:
  - **Legenda da figura** (ex.: "Figura 1 — AUTOR. *Obra*. Técnica, dimensões. Local, ano.") faz parte da
    própria imagem; **não** a transcreva — ela chega ao aluno pela imagem renderizada.
  - **Fonte do texto corrido** (ex.: "Disponível em: …" que credita o parágrafo lido) é texto da página:
    **mantenha** em `|t:legenda|…|/t:legenda|` e **posicione exatamente onde aparece no original** (antes
    ou depois da imagem, conforme a fonte) — não a desloque.
- **Lacunas: sinalize, não adivinhe.** Se um trecho de texto estiver ilegível ou ausente na fonte, marque
  com `[ilegível]` em vez de supor o conteúdo.
- **Única exceção:** o campo `comment` de cada alternativa (seção 4D) é material didático **gerado**
  propositalmente e fica separado do texto original — ele pode, inclusive, comentar a imagem, pois não
  integra o enunciado.

> **Exemplo (questão só com imagem).** No PDF, a questão traz uma foto, o crédito e a pergunta. O
> `statement` correto é apenas:
> ```
> |img|ENEM_2025_REG_D1_05_ING.jpg|/img||t:l||t:legenda|Disponível em: …|/t:legenda||t:l|A pergunta da questão
> ```
> **Errado** seria acrescentar um `|t:t|Imagem de um balcão com três copos…|t:l|` descrevendo/transcrevendo
> a foto: esse texto não existe no PDF.

### Quebras de linha: títulos, rótulos e listas

Mesmo sendo só formatação, a posição das quebras `|t:l|` precisa refletir a diagramação do original:

- **Título seguido de `|t:l|`.** Todo `|t:titulo|…|/t:titulo|` é seguido de `|t:l|` antes do corpo —
  seja um parágrafo `|t:t|` ou uma `|img|`. O título **não** fica colado ao conteúdo seguinte.
  Ex.: `|t:titulo|Título|/t:titulo||t:l||t:t|Primeiro parágrafo…|t:l|`
  - *Exceção (já no exemplo da seção 2):* um subtítulo/verso centralizado `|t:c|` pode vir logo após o
    título, sem `|t:l|` entre eles (`|t:titulo|…|/t:titulo||t:c|Subtítulo|/t:c||t:l|`).
- **Rótulo de seção em linha própria.** Rótulos como "TEXTO I", "TEXTO II" ficam **separados** do título
  da obra por `|t:l|`. Não concatene rótulo e título numa só linha.
  - **Errado:** `|t:titulo|TEXTO I — Os Doze Trabalhos de Hércules|/t:titulo|`
  - **Certo:** `|t:titulo|TEXTO I|/t:titulo||t:l||t:titulo|Os Doze Trabalhos de Hércules|/t:titulo||t:l|`
- **Itens de lista, um por linha.** Em enumerações ("1 – …; 2 – …; 3 – …"), separe cada item com `|t:l|`,
  preservando o texto exatamente como no original.
  - **Errado:** `|t:t|1 – item um; 2 – item dois; 3 – item três.|t:l|`
  - **Certo:** `|t:t|1 – item um;|t:l|2 – item dois;|t:l|3 – item três.|t:l|`

### Textos compartilhados por grupos de questões

Alguns textos-base (um poema, um gráfico, um trecho em inglês, uma tabela) servem de apoio a **um grupo de
questões** (ex.: "Texto para as questões 10 a 12"). Como cada questão é importada e respondida de forma
independente, **o texto compartilhado deve ser repetido integralmente no `statement` de cada questão do
grupo** — incluindo título, legenda, imagem e markup. Não use referências do tipo "veja o texto da questão
anterior": cada questão precisa ser autossuficiente para renderizar corretamente sozinha na Roleta/simulado.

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
    "hasLanguageSelection": true,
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
      "statement": "|t:t|Texto do enunciado, com fórmula |math|E = mc^2|/math| no meio.|t:l||t:legenda|Fonte, 2024.|/t:legenda||t:l|A pergunta principal",
      "answers": [
        { "label": "A", "text": "Alternativa A", "correct": false, "comment": "Por que A é distrator: explicação do erro." },
        { "label": "B", "text": "Alternativa B", "correct": false, "comment": "Por que B é distrator: explicação do erro." },
        { "label": "C", "text": "Alternativa C", "correct": false, "comment": "Por que C é distrator: explicação do erro." },
        { "label": "D", "text": "Alternativa D", "correct": true,  "comment": "Por que D é a correta: raciocínio que leva ao gabarito." },
        { "label": "E", "text": "Alternativa E", "correct": false, "comment": "Por que E é distrator: explicação do erro." }
      ]
    }
  ]
}
```

Campos efetivamente usados pelo import: `exam.{examCode, name, year, examType, examDay, durationMinutes, tags, hasLanguageSelection}`
e `questions[].{questionCode, language, questionType, difficulty, subject, optionText, tags, statement, answers}`.
Cada item de `answers` usa `{label, text, correct, comment}` — onde `text` é o texto da alternativa (com
markup, incluindo `|math|`) e `comment` é a explicação didática gravada em `answers.comment` (ver seção 4D).
Campos desconhecidos são **ignorados** (`@JsonIgnoreProperties(ignoreUnknown = true)`).

> **Seleção de língua estrangeira (`exam.hasLanguageSelection`).** Em provas como ENEM/FUVEST, o aluno
> escolhe a língua estrangeira (inglês ou espanhol). Marque `"hasLanguageSelection": true` no `exam` (default
> `false`) quando a prova tiver questões em mais de uma língua. As questões de língua estrangeira são
> distinguidas — como já é a convenção do seed — pelo **`optionText`** da questão (`"ingles"` = inglês,
> `"espanhol"` = espanhol), mantendo `language: "pt_br"`; as questões do tronco comum ficam sem `optionText`.
> Por robustez o sistema também reconhece `language` = `en`/`es` e o sufixo `_ING`/`_ESP` do `questionCode`.
> Com a flag ativa, ao iniciar a prova o aluno escolhe o idioma e passa a ver **apenas** as questões neutras +
> a língua escolhida — a outra língua some da prova, da contagem de questões e da correção. A flag também
> pode ser ligada/desligada depois na tela de revisão (`/admin/provas/{id}/revisar`).

> **Markup em alternativas e fidelidade.** O markup da seção 2 (inclusive `|math|`, `|t:i|`, `|img|`) vale
> tanto em `statement` quanto em `answers[].text`. O conteúdo dos dois campos deve ser **fiel ao original,
> sem devaneios** (seção 2). Já o `comment` é o único campo de conteúdo **gerado** (didático) e não faz
> parte do texto original da prova.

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
      "statement": "<enunciado com markup |t:t|, |t:c|, |t:l|, |math|, |img|, etc.>",
      "answers": [
        { "label": "A", "text": "<texto da alternativa, com markup se necessário>", "correct": false, "comment": "<explicação didática da alternativa>" },
        ...
      ]
    }
  ]
}

Regras de markup (valem para o enunciado E para o texto das alternativas):
- Parágrafos de texto: |t:t|...|t:l|
- Poemas/citações centradas: |t:c|...|/t:c|
- Títulos: |t:titulo|...|/t:titulo|
- Legendas de fonte: |t:legenda|...|/t:legenda|
- Itálico: |t:i|...|/t:i|
- Imagens: substitua por |img|ENEM_{ANO}_REG_D{DIA}_{NUM}_{LINGUA}.jpg|/img|
- Fórmula, fração, expoente, fórmula química, unidade composta ou equação: |math|<LaTeX>|/math|
    Ex.: |math|\frac{1}{2}|/math|, |math|x^{2}|/math|, |math|\mathrm{H_2SO_4}|/math|, |math|\mathrm{m/s^2}|/math|, |math|2x + 3 = 7|/math|
    Sempre LaTeX (nunca ½, x², H₂O em Unicode). Use \mathrm{...} em fórmulas químicas e unidades.
- Áreas do ENEM Dia 1: Q1-45 = Linguagens, Q46-90 = Ciências Humanas
- examType deve ser "ENEM" (a família), não a modalidade

Regras de FIDELIDADE (não invente nada):
- Transcreva enunciado e alternativas EXATAMENTE como no original: mesma grafia, acentuação, pontuação e
  ordem das alternativas. Não corrija, não reescreva, não resuma, não complete.
- Não invente dados, números, nomes, fontes, alternativas nem trechos ausentes. Markup é só formatação.
- Trecho ilegível ou faltante → escreva [ilegível]. Nunca adivinhe o conteúdo.

Texto compartilhado por grupo de questões (ex.: "Texto para as questões 10 a 12"):
- Repita o texto-base INTEGRALMENTE no statement de CADA questão do grupo (com título, legenda, imagem e
  markup). Cada questão deve ser autossuficiente; não use "veja o texto anterior".

Campo "comment" (explicação didática — este é o ÚNICO campo que você GERA, não transcreve):
- Preencha um comment para CADA alternativa.
- Na alternativa correta: explique o raciocínio COMPLETO que leva ao gabarito, passo a passo.
- Em cada alternativa incorreta (distrator): explique por que está errada e qual é a pegadinha.
- COMENTÁRIOS DETALHADOS (obrigatório): cada comment deve ser uma mini-resolução, não uma frase solta.
  Em exatas, mostre o caminho do cálculo (fórmula usada, substituição dos números, resultado) e, no
  distrator, de onde vem o número errado (a conta que o aluno provavelmente fez). Em humanas/linguagens,
  cite o trecho/conceito que sustenta a resposta e explique o erro de interpretação de cada distrator.
  Mire em 3 a 5 frases por alternativa (a correta pode ser mais longa). Evite comentários de uma linha.
- Tom descontraído, como um professor de cursinho explicando para a turma: direto, leve, didático, sem
  enrolação. Pode usar uma analogia rápida. Continue 100% fiel ao conteúdo e ao gabarito da prova.

Texto da prova:
[COLE O TEXTO AQUI]
```

> Se preferir, gere primeiro o JSON sem `comment` (transcrição fiel) e, num segundo passo, peça à IA
> apenas para preencher os `comment` de cada alternativa — assim a transcrição fica isolada da parte
> gerada e fica mais fácil revisar a fidelidade.

### 4D. Comentários didáticos por alternativa

Cada alternativa tem um campo `comment` (coluna `answers.comment`, migration V43) com a explicação que
aparece ao aluno após responder. O objetivo é que, ao ver o gabarito, o aluno entenda **por que a correta
está certa** e **por que cada distrator está errado**.

- **Alternativa correta:** descreva o raciocínio/cálculo/interpretação que conduz ao gabarito.
- **Alternativas incorretas (distratores):** aponte o erro específico de cada uma — a conta trocada, a
  interpretação equivocada, a "casca de banana" que o examinador colocou.
- **Detalhamento (obrigatório):** o `comment` deve ser uma **mini-resolução**, não uma frase de efeito.
  Use de **3 a 5 frases** por alternativa (a correta pode ser mais longa). Em questões de exatas, **mostre
  a conta**: a fórmula empregada, a substituição dos valores e o resultado; nos distratores, indique de
  qual erro de conta aquele número provavelmente saiu. Em humanas/linguagens, **ancore no texto**: cite o
  trecho ou o conceito que justifica a resposta e explique exatamente onde a interpretação do distrator
  escorrega. O aluno deve conseguir aprender a questão lendo só o comentário, sem precisar de outra fonte.
- **Tom:** professor de cursinho — descontraído, direto e didático, sem floreio acadêmico. Uma analogia
  curta é bem-vinda quando ajuda a fixar.
- **Fidelidade:** o comentário é material **gerado**, mas precisa respeitar o gabarito e o conteúdo real da
  questão. Não contrarie a alternativa marcada como `correct: true` nem invente fatos sobre o enunciado.
- **Marcação (igual à do enunciado):** o `comment` usa o MESMO markup do resto do JSON. Toda expressão
  matemática vai em `|math|...|/math|` com LaTeX (ex.: `|math|10^{4}|/math|`, `|math|\frac{3}{4}|/math|`,
  `|math|\operatorname{sen}(2x)|/math|`); fórmulas químicas e unidades com expoente usam `\mathrm{}` dentro
  do `|math|` (ex.: `|math|\mathrm{CO_2}|/math|`, `|math|\mathrm{CaCO_3}|/math|`, `|math|\mathrm{m/s^2}|/math|`,
  `|math|\mathrm{g/mol}|/math|`). **Nunca** use Unicode para matemática/química (nada de ×, ·, ≈, →, √, ², ³,
  α, π, Δ, CO₂): troque por `\times`, `\cdot`, `\approx`, `\rightarrow`, `\sqrt{}`, `^{2}`, `\alpha`, `\pi`,
  `\Delta`, `\mathrm{CO_2}`. Unidades simples faladas inline (cm, m, g, mol, dB, Hz, kJ) podem ficar como
  texto, como no enunciado.

Exemplo (questão de matemática) — note a profundidade esperada:

```json
"answers": [
  { "label": "A", "text": "12", "correct": false,
    "comment": "Esse 12 aparece quando se soma antes de multiplicar: o aluno faz (2+1)×4 em vez de respeitar a ordem das operações. A pegadinha clássica é justamente essa inversão — multiplicação e divisão vêm antes da soma." },
  { "label": "B", "text": "15", "correct": true,
    "comment": "Gabarito. Na expressão 3 + 4×3, resolve-se primeiro a multiplicação (4×3 = 12) e só depois a soma (3 + 12 = 15). A regra é sempre essa ordem: parênteses, potências, multiplicação/divisão e, por fim, soma/subtração — chegando diretinho no 15." }
]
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
        comment = ans.get("comment", "").replace("'", "''")
        print(f"INSERT INTO answers(answer_id, question_id, label, statement, is_correct, position, comment, created_at) "
              f"VALUES ('{a_id}', '{q_id}', '{label}', '{text}', {correct}, {i}, '{comment}', now());")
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
| POST   | `/api/admin/provas` | Upload multipart (`file` = `.json` ou `.pdf` + `images[]` opcional). Limite **20 MB**. `images[]` é persistido no **R2** (seção 7). |
| POST   | `/api/admin/provas/{provaId}/images` | Envia imagens avulsas para uma prova existente → **R2** (seção 7) |
| GET    | `/api/admin/provas?status=` | Lista uploads (mais recentes primeiro; filtro opcional por status) |
| GET    | `/api/admin/provas/exams?q=&status=` | Lista **todas** as provas do sistema (inclusive seedadas) para edição/métricas (`q` = busca por nome/código) |
| GET    | `/api/admin/provas/{provaId}` | Detalhe para revisão (questões **com gabarito** e `comment` por alternativa) |
| PATCH  | `/api/admin/provas/{provaId}/status` | Muda status: `DRAFT` \| `PUBLISHED` \| `SCHEDULED` |
| PUT    | `/api/admin/provas/{provaId}` | Edita metadados da prova (nome, banca, ano, dia, duração, tags) |
| DELETE | `/api/admin/provas/{provaId}` | Exclui a prova inteira (questões, alternativas, imagens no R2 e uploads) |
| POST   | `/api/admin/provas/{provaId}/questions` | Adiciona uma questão em branco (5 alternativas A–E) |
| PUT    | `/api/admin/provas/{provaId}/questions/{questionId}` | Edita enunciado/dificuldade/disciplina/tipo/alternativas (texto, gabarito e `comment` de cada alternativa) |
| DELETE | `/api/admin/provas/{provaId}/questions/{questionId}` | Remove uma questão |

> **Métricas (outro controller):** `GET /api/admin/metrics/exams` (acessos, usuários distintos, concluídas, % média por prova) e `GET /api/admin/metrics/exams/{id}/access?days=` (série de acessos por dia) — usados na página admin "Métricas de provas".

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
  (invisível ao aluno até publicar). Grava `answers.comment` quando presente. Retorna avisos de qualidade.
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

> **Lembrete de fidelidade (seção 2):** o `statement` traz **apenas** a tag `|img|`. Não descreva a
> imagem nem transcreva o texto contido nela — o aluno recebe esse conteúdo pela própria imagem
> renderizada. Descrever/transcrever a imagem é conteúdo inventado.

**Fluxo atual (Cloudflare R2 — implementado):**
1. As imagens são enviadas junto da prova (`images[]` em `POST /api/admin/provas`) **ou** avulsas para
   uma prova existente (`POST /api/admin/provas/{provaId}/images`). O `AdminProvaService` **persiste** o
   binário no **Cloudflare R2** (chave `questions/<nome>`, via `R2StorageService`) e registra na tabela
   `question_assets` (`storage_key`, `content_type`, `sha256`). Validação por magic bytes (JPEG/PNG/WebP).
2. O nome do arquivo deve corresponder exatamente ao código do markup (ex.: `ENEM_2025_REG_D1_05_ING.jpg` →
   `|img|ENEM_2025_REG_D1_05_ING.jpg|/img|`). A chave no R2 fica `questions/ENEM_2025_REG_D1_05_ING.jpg`.
3. A leitura é **pública pela CDN do R2**: o frontend resolve por convenção via `ImageUrlService`
   (`${cdnBaseUrl}/questions/CODIGO.jpg`), **sem** chamar `/api/images/map`. Configure `R2_*` no
   `backend/.env` e `cdnBaseUrl` em `frontend/src/environments/environment.ts`.
4. Sem credenciais R2, o storage fica em **no-op** (nada é gravado) — questões sem imagem seguem funcionando.

> O armazenamento de imagens é **exclusivamente Cloudflare R2**. A antiga integração com Google Drive
> (`modules/images`, `GET /api/images/map`) foi **removida** do código.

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

-- 7. Conferir que toda alternativa tem comentário didático preenchido
SELECT q.question_code, a.label
FROM questions q
JOIN answers a ON a.question_id = q.question_id
JOIN exams e ON e.exam_id = q.exam_id
WHERE e.exam_code = 'ENEM_2025'
  AND (a.comment IS NULL OR btrim(a.comment) = '')
ORDER BY q.question_code, a.label;
-- Deve retornar 0 linhas se todas as alternativas têm comentário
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
[ ] 7. Conferir fidelidade: nada inventado; imagens entram só como |img| (sem descrever/transcrever a imagem)
[ ] 7a. Legendas de figura não transcritas; fonte do texto mantida na posição do original
[ ] 7b. Formatação: título seguido de |t:l|; "TEXTO I/II" em linha própria; itens de lista um por linha
[ ] 8. Converter fórmulas/frações/expoentes/química/unidades/equações para |math|<LaTeX>|/math|
[ ] 9. Repetir o texto-base integralmente em cada questão de um grupo compartilhado
[ ] 10. Preencher o comment de CADA alternativa (correta + distratores), tom de professor de cursinho,
        DETALHADO (mini-resolução de 3 a 5 frases; em exatas mostre a conta, em humanas ancore no texto),
        usando o MESMO markup do enunciado (matemática/química em |math|...|/math| com \mathrm{}, sem Unicode)
[ ] 11. Identificar questões com imagem e subir os .jpg no Drive (nome == código do markup)
[ ] 12. Importar:
        Método A → POST /api/admin/provas (arquivo .json) na tela /admin/provas
        Método B → gerar INSERTs (seção 5) e rodar no Neon
[ ] 13. Conferir os avisos de importação (Método A) ou as queries (seção 8, inclui query 7 de comentários)
[ ] 14. Revisar/corrigir questões em /admin/provas/{id}/revisar (Método A)
[ ] 15. Publicar: PATCH status → PUBLISHED (ou status='PUBLISHED' no SQL)
[ ] 16. Testar no frontend: listar a prova, iniciar tentativa, responder questão
[ ] 17. Verificar renderização de imagens, |math| e markup (enunciado e alternativas) no simulado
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
| `backend/.../db/migration/V43__add_comment_to_answers.sql` | Coluna `answers.comment` (explicação didática por alternativa) |
| `backend/.../db/migration/V72__add_source_question_code_to_questions.sql` | Coluna `questions.source_question_code` (guarda o `questionCode` original do JSON; exibido na revisão) |
| `backend/.../modules/storage/R2StorageService.java` | Armazenamento das imagens no Cloudflare R2 (S3-compatível); `question_assets` rastreia os objetos |
| `frontend/.../core/services/image-url.service.ts` | Resolve `|img|CODIGO|` → `${cdnBaseUrl}/questions/CODIGO` (CDN do R2) |

---

## 11. Pendências conhecidas

- **Extração automática de PDF** — hoje `.pdf` vira `REVIEW_REQUIRED` (estruturação manual em JSON).
  Planejado: extração mecânica (texto + imagens, Apache PDFBox) gerando um rascunho DRAFT; markup e
  comentários ficam para uma etapa com LLM (abordagem híbrida faseada).
- **Re-seed da FUVEST 2026** — a migration de dados original (`V22__import_fuvest_2026_fase1`) foi
  perdida no merge da branch admin; os dados seguem no banco, mas o seed precisa ser recriado a
  partir do JSON (via `POST /api/admin/provas` ou novo INSERT).
