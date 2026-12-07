# TRI_REGRAS.md — Regras de implementação da TRI (ENEM) no sistema

> Documento de regras para implementar o cálculo de nota por **Teoria de Resposta
> ao Item (TRI)**, modelo logístico de 3 parâmetros (ML3), como no ENEM.
> Baseado em fontes primárias do INEP (notas técnicas, "Procedimentos de análise",
> "Entenda a sua nota no Enem") e literatura de TRI (Andrade/Tavares/Valle; ETS).
> Última atualização: 2026-06-14.

---

## 0. Visão geral do fluxo

```
        ITENS (banco)                      RESPOSTAS (candidato)
   ┌───────────────────────┐          ┌──────────────────────────┐
   │ id, gabarito,          │          │ id_item -> alternativa    │
   │ a, b, c (se houver)    │          │ marcada (A..E ou branco)  │
   └───────────┬───────────┘          └───────────┬──────────────┘
               │                                  │
               ▼                                  ▼
     [1] SEPARAR itens             [2] CORRIGIR: alternativa == gabarito ? 1 : 0
     COM parâmetros  x  SEM                       │
               │                                  │
               ▼                                  ▼
   ┌───────────────────────────────────────────────────────┐
   │ [3] ESTIMAR θ por EAP usando SOMENTE os itens com      │
   │     parâmetros válidos (a,b,c) + vetor de respostas    │
   └───────────────────────────┬───────────────────────────┘
                               ▼
   ┌───────────────────────────────────────────────────────┐
   │ [4] CONVERTER θ -> nota:  nota = 100*θ + 500           │
   └───────────────────────────────────────────────────────┘
                               ▼
                    SAÍDA: θ, PSD (precisão), nota
```

**Princípio que rege tudo:** a TRI usa o **padrão de respostas** (quais itens, com
quais parâmetros), não apenas a contagem de acertos. Por isso dois candidatos com o
mesmo número de acertos podem ter notas diferentes ("coerência pedagógica").

---

## 1. O modelo matemático (ML3) — REGRA FIXA

Probabilidade de um candidato com proficiência `θ` acertar o item `i`:

```
P_i(θ) = c_i + (1 - c_i) * 1 / (1 + e^( -D * a_i * (θ - b_i) ))
```

| Símbolo | Nome              | Significado                                                        | Faixa típica |
|---------|-------------------|-------------------------------------------------------------------|--------------|
| `a_i`   | discriminação     | poder de separar quem domina de quem não domina                   | 0,5 – 3,0 (a>0) |
| `b_i`   | dificuldade       | posição do item na escala θ; maior = mais difícil                 | −3 a +3 |
| `c_i`   | acerto casual     | probabilidade de acertar "no chute" (assíntota inferior)          | 0 a ~0,3 (0≤c<1) |
| `θ`     | proficiência      | traço latente do candidato (a incógnita a estimar)                | ~ −4 a +4 |
| `D`     | constante escala  | fator de escala (ver REGRA D abaixo)                              | 1,0 ou 1,702 |

### REGRA D (constante de escala) — CRÍTICA
- `D` **deve ser a mesma** que foi usada para **calibrar** os parâmetros que você carregar.
  Misturar parâmetros calibrados com D=1,0 e calcular com D=1,7 (ou vice-versa) **dá nota errada**.
- Nenhuma fonte primária do INEP fixa publicamente o `D` operacional. Portanto:
  - Deixe `D` **configurável** no sistema (não "hard-coded").
  - Ao importar um lote de parâmetros, **registre junto qual D ele assume**.
  - Default sugerido: `D = 1.0` (a menos que a fonte dos parâmetros diga 1,702).

---

## 2. Itens COM parâmetros x itens SEM parâmetros — REGRA CENTRAL

O sistema terá itens das duas naturezas. **Nunca** misture os dois no mesmo cálculo.

### 2.1 Estados possíveis de um item
Defina um campo de status por item, por exemplo:

| Status            | Tem a,b,c? | Pode entrar no cálculo de θ? |
|-------------------|-----------|------------------------------|
| `CALIBRADO`       | Sim       | **Sim**                      |
| `NAO_CALIBRADO`   | Não       | **Não** (até ser calibrado)  |
| `ANULADO`         | (ignora)  | Não (remover do cálculo)     |

### 2.2 REGRAS de uso
1. **Apenas itens `CALIBRADO`** entram na verossimilhança/EAP.
2. Itens `NAO_CALIBRADO` e `ANULADO` são **excluídos do cálculo de θ** (não contam
   como erro nem como acerto — simplesmente não participam).
3. Carregue os parâmetros **à parte** (arquivo/tabela separada), referenciando o item
   pelo `id`. Um item só vira `CALIBRADO` quando recebe `a, b, c` válidos + o `D` da calibração.
4. **Validação ao carregar parâmetros:** rejeite `a ≤ 0`, `c < 0`, `c ≥ 1`. Registre
   o lote/fonte e o `D` assumido.
5. **Consistência de escala:** todos os itens `CALIBRADO` usados num mesmo cálculo
   devem estar **na mesma escala** (mesmo grupo de referência / mesma calibração).
   Não combine parâmetros de calibrações independentes sem equalização (equating).

### 2.3 O que fazer com os itens SEM parâmetros
Dois caminhos — escolha por contexto:

- **(A) Tem como obter parâmetros reais:** baixe dos **microdados do ENEM**
  (o INEP publica `a, b, c` dos itens desde 2022). Faça um *loader* que casa
  `id_item -> (a,b,c)` e promove o item a `CALIBRADO`.
- **(B) São itens próprios (simulado autoral) sem parâmetros:** será preciso
  **calibrar** com respostas de muitos candidatos (centenas+), via método marginal
  (E-M / bayesiano). Enquanto não houver calibração, o item fica `NAO_CALIBRADO`
  e **não** entra na nota TRI (no máximo entra numa nota provisória por acertos brutos).

> REGRA prática: o cálculo TRI só é confiável com um número mínimo de itens calibrados
> por área (o ENEM usa 45). Com poucos itens calibrados, exiba a nota como **estimativa
> de baixa precisão** (use o PSD) ou caia para escore bruto.

---

## 3. Estimação da proficiência θ — método EAP (REGRA do ENEM)

O ENEM usa **EAP (Expected a Posteriori)** — bayesiano. NÃO use MLE pura como método
principal (a MLE dá θ infinito para quem acerta tudo ou erra tudo).

### 3.1 Verossimilhança (independência local)
Para um vetor de respostas `u = (u_1, ..., u_n)` com `u_i ∈ {0,1}`, sobre os itens
**calibrados**:

```
L(θ) = Π_i  P_i(θ)^(u_i) * (1 - P_i(θ))^(1 - u_i)
```

> IMPLEMENTAÇÃO: calcule em **log** e exponencie no fim, para evitar underflow:
> `logL(θ) = Σ_i [ u_i*ln(P_i) + (1-u_i)*ln(1-P_i) ]`.

### 3.2 Fórmula do EAP (quadratura gaussiana, 40 pontos)
```
        Σ_q  X_q * L(X_q) * A(X_q)
θ_EAP = ─────────────────────────────
          Σ_q  L(X_q) * A(X_q)
```
- `X_q` = pontos (nós) de quadratura na escala de θ (ENEM: **40 pontos**).
- `A(X_q)` = pesos ∝ densidade da priori **N(0,1)** (grupo de referência), normalizados.
- `L(X_q)` = verossimilhança avaliada em θ = X_q.

### 3.3 Precisão — PSD (Posterior Standard Deviation)
```
PSD = sqrt(  Σ_q (X_q - θ_EAP)^2 * L(X_q) * A(X_q)  /  Σ_q L(X_q) * A(X_q)  )
```
Use o PSD como medida de confiança da nota (quanto menor, mais precisa).

### 3.4 Algoritmo passo a passo (pseudo)
```
entrada: itens_calibrados[], respostas[], D, nós[40], pesos[40]
num = 0;  den = 0
para cada q em 0..39:
    θq = nós[q]
    logL = 0
    para cada item i em itens_calibrados:
        P = c_i + (1-c_i)/(1+exp(-D*a_i*(θq - b_i)))
        P = clamp(P, 1e-12, 1-1e-12)
        logL += (u_i==1) ? ln(P) : ln(1-P)
    L = exp(logL)
    peso = L * pesos[q]
    num += θq * peso
    den += peso
θ_EAP = num / den
# PSD
var = 0
para cada q: var += (nós[q]-θ_EAP)^2 * L_q * pesos[q]
var /= den
PSD = sqrt(var)
saída: θ_EAP, PSD
```

> Os 40 nós podem ser igualmente espaçados em [−4, +4] com pesos = densidade N(0,1)
> normalizada (quadratura retangular ponderada, estilo Bock-Mislevy). Alternativa:
> nós/pesos de Gauss-Hermite tabelados. Mantenha a escolha **isolada** numa função.

---

## 4. Conversão para a escala 0–1000 — REGRA FIXA

```
nota = 100 * θ_EAP + 500
```
- `500` = média do grupo de referência (concluintes do ensino médio de 2009).
- `100` = desvio-padrão de referência.
- **Uma escala por área de conhecimento.** Notas de áreas diferentes NÃO são comparáveis.
- A nota pode ser qualquer real (ex.: 632,6). NÃO trave artificialmente em [0, 1000];
  mínimos e máximos dependem dos itens da prova.

> Se você usar parâmetros calibrados numa escala (média/desvio) diferente, ajuste a
> transformação para a mesma âncora. Mantenha `media=500` e `desvio=100` configuráveis.

---

## 5. Regras de correção das respostas

1. `acerto = (alternativa_marcada == gabarito) ? 1 : 0`.
2. **Em branco ou anulada pelo candidato = 0** (erro), conforme o INEP.
3. **Item ANULADO pelo órgão** = remover do cálculo (não conta para ninguém).
4. Sempre vale a pena "chutar": uma resposta certa nunca diminui a nota; em branco
   é corrigido como erro.

---

## 6. Contrato de dados (inputs/outputs)

### Entrada — por item
| Campo        | Tipo    | Obrigatório | Observação |
|--------------|---------|-------------|------------|
| `id`         | string  | sim         | chave para casar com respostas e parâmetros |
| `gabarito`   | char    | sim         | alternativa correta |
| `a`          | double  | só se CALIBRADO | discriminação (>0) |
| `b`          | double  | só se CALIBRADO | dificuldade |
| `c`          | double  | só se CALIBRADO | acerto casual [0,1) |
| `status`     | enum    | sim         | CALIBRADO / NAO_CALIBRADO / ANULADO |
| `D_calib`    | double  | recomendado | D usado na calibração desse parâmetro |

### Entrada — por candidato
| Campo        | Tipo            | Observação |
|--------------|-----------------|------------|
| `id_candidato` | string        | |
| `area`       | enum            | LINGUAGENS / HUMANAS / NATUREZA / MATEMATICA |
| `respostas`  | map id->alt     | alternativa marcada por item (ou branco) |

### Saída
| Campo   | Tipo   | Observação |
|---------|--------|------------|
| `theta` | double | proficiência estimada (escala 0,1) |
| `psd`   | double | precisão (desvio-padrão a posteriori) |
| `nota`  | double | escala do ENEM (100*θ+500) |
| `area`  | enum   | área correspondente |
| `nItensUsados` | int | quantos itens CALIBRADO entraram no cálculo |

---

## 7. Checklist de implementação

- [x] `Item` com `status` e parâmetros opcionais; validação `a>0`, `0≤c<1`.
- [x] Carregar parâmetros **de fonte separada** (CSV microdados / tabela própria), casando por `id`.
- [x] Filtrar para o cálculo **somente** itens `CALIBRADO` da **mesma escala**.
- [x] Corrigir respostas (gabarito; branco/anulada = 0; item anulado = fora).
- [x] EAP com 40 pontos de quadratura + priori N(0,1) + log-verossimilhança.
- [x] Calcular PSD.
- [x] Converter `nota = 100*θ + 500` (config. por área).
- [x] `D` configurável e registrado junto de cada lote de parâmetros.
- [ ] Fallback/aviso quando há poucos itens calibrados (PSD alto). *(política a definir)*
- [x] Módulo de **calibração** (E-M/bayesiano) para itens próprios.

> Itens marcados `[x]` já estão implementados no projeto (ver seção 9).

---

## 8. Armadilhas (NÃO faça)

- ❌ Tratar `a, b, c` como "pesos" e somar — o INEP afirma explicitamente que isso é errado.
- ❌ Misturar itens calibrados em escalas/D diferentes no mesmo cálculo.
- ❌ Usar MLE pura como método principal (θ infinito em tudo-certo/tudo-errado).
- ❌ Comparar notas entre áreas diferentes.
- ❌ Incluir itens sem parâmetros no EAP (eles não têm CCI definida).
- ❌ Travar a nota em [0,1000] de forma rígida.

---

## 9. Implementação de referência (classes Java deste projeto)

Estrutura criada em `src/main/java/br/com/enem/tri/` (Maven, Java 17+, Apache Commons Math). 7 testes passando.

### 9.1 Modelo de dados
| Classe | Papel |
|--------|-------|
| `StatusItem` | enum `CALIBRADO` / `NAO_CALIBRADO` / `ANULADO` |
| `Item` | item imutável; fábricas `calibrado(id,gab,a,b,c)`, `naoCalibrado(id,gab)`, `anulado(id,gab)`; `comParametros(a,b,c)` promove a CALIBRADO |
| `RespostaParticipante` | vetor de respostas 0/1 + `corrigir(itens, alternativasMarcadas)` (branco/anulada = 0) |
| `ModeloLogistico3P` | fórmula da CCI (ML3) |
| `GradeQuadratura` | 40 nós + pesos da priori N(0,1), compartilhada |

### 9.2 Cálculo da nota
| Classe | Papel |
|--------|-------|
| `EapEstimator` | estima θ por EAP; **ignora automaticamente** itens não-CALIBRADO; retorna θ, PSD e `itensUsados` |
| `EscalaEnem` | `nota = 100·θ + 500` (média/desvio configuráveis por área) |
| `CalculadoraTri` | orquestra → `NotaTri(theta, psd, nota, totalAcertos, itensUsados)` |

### 9.3 OPÇÃO A — `MicrodadosLoader` (você TEM os parâmetros)
Lê o CSV de itens dos microdados do INEP e devolve `Item`s já classificados por status.
- Casa colunas **pelo nome do cabeçalho** (robusto à ordem variar entre anos): `CO_ITEM`,
  `TX_GABARITO`, `SG_AREA`, `NU_PARAM_A/B/C`, `IN_ITEM_ABAN`, `CO_PROVA`, `TP_LINGUA` (todos
  configuráveis via `MicrodadosLoader.Config`).
- Defaults: separador `;`, encoding ISO-8859-1, **decimal com ponto OU vírgula**.
- Regras aplicadas: `IN_ITEM_ABAN=1` → `ANULADO`; `a,b,c` presentes e válidos → `CALIBRADO`;
  caso contrário → `NAO_CALIBRADO`.
- Saída: `Resultado(itens, areaPorItem, calibrados, naoCalibrados, anulados)` + `agruparPorArea()`.
- **Lembrete D:** configure o `EapEstimator` com o mesmo `D` da calibração dos parâmetros.

```java
var r = new MicrodadosLoader().carregar(Path.of("ITENS_PROVA_2023.csv"));
var matematica = r.agruparPorArea().get(AreaConhecimento.MATEMATICA);
```

### 9.4 OPÇÃO B — `CalibradorItens` (você NÃO tem os parâmetros)
Estima `a, b, c` a partir das respostas de muitos candidatos, pelo método do ENEM:
**máxima verossimilhança marginal via algoritmo EM (Bock-Aitkin)** com **prioris bayesianas
brandas** (lognormal em `a`, normal em `b`, Beta em `c`) e otimização por item com
`PowellOptimizer` (Commons Math) no passo M.
- `CalibradorItens.Config`: `D`, `pontosQuadratura`, `estimarC`/`cFixo`/`cMaximo`,
  `maxIteracoesEM`, `tolerancia`, e os hiperparâmetros das prioris.
- `montarMatrizAcertos(itens, marcadas)` constrói a matriz P×I de 0/1 a partir do gabarito.
- `calibrar(itens, respostas)` → `Resultado(itens, iteracoes, convergiu, maxVariacaoFinal)`,
  com os itens já `CALIBRADO`.
- Validação real (round-trip sintético): converge e recupera os parâmetros (corr. de `b` > 0,95).

```java
var cfg = new CalibradorItens.Config();
cfg.estimarC = false; cfg.cFixo = 0.2;   // estável para itens próprios; ative estimarC só com muito dado
var res = new CalibradorItens(cfg).calibrar(itensProprios, matrizAcertos);
```

> **Recomendação prática:** comece a calibração de itens próprios com `c` fixo (~0,2). Estimar
> `a`, `b` e `c` simultaneamente (3PL completo) é instável com poucos itens/candidatos — por isso
> as prioris existem; ative `estimarC=true` apenas com grande volume de dados.

### 9.5 Demos executáveis
- `DemoTri` — coerência pedagógica (mesmo nº de acertos, notas diferentes).
- `DemoCalibracao` — gera dados sintéticos, calibra (Opção B) e calcula a nota com os itens recém-calibrados.

---

## 10. Fontes (primárias)
- INEP — "Entenda a sua nota no Enem: guia do participante" (2021).
- INEP — "ENEM: procedimentos de análise" (fórmulas EAP, escala θ(500,100)).
- INEP — Nota técnica TRI (Karino & Andrade); Nota técnica procedimento de cálculo.
- INEP — Calibração de parâmetros (Ruben Klein, grupos múltiplos).
- INEP — Microdados do ENEM (parâmetros a,b,c desde 2022): gov.br/inep → microdados.
- Andrade, Tavares & Valle — "Teoria da Resposta ao Item" (2000).
- ETS Research Report (Kim, 2015, doi 10.1002/ets2.12057) — MLE vs EAP/MAP.
- Biblioteca Java: github.com/meyerjp3/psychometrics (jmetrik).
