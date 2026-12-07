# Diretivas para Alteracao de Cores do Sistema

## Objetivo

Alterar as cores do sistema para aproximar a interface da referencia visual do projeto **Simulado Game**, mantendo a estrutura, componentes, espaçamentos e funcionalidades existentes.

A alteracao deve ser feita preferencialmente por variaveis CSS globais, tokens de tema ou arquivo equivalente usado pelo projeto. Evite alterar regras isoladas em muitos componentes se existir uma camada central de tema.

## Regras Gerais

- Nao alterar layout, textos, rotas, regras de negocio ou comportamento dos componentes.
- Nao substituir componentes existentes.
- Nao mudar tamanhos, margens, fontes ou responsividade, exceto se alguma cor exigir pequeno ajuste de contraste.
- Manter branco e quase branco apenas nas areas de cards, campos e paineis claros.
- Aplicar os tons de verde/azul esverdeado como identidade principal.
- Usar dourado apenas para moedas, medalhas, conquistas ou elementos de recompensa.
- Usar cinza apenas para icones inativos, toggles desligados, bordas neutras e textos secundarios.
- Garantir contraste suficiente para leitura.

## Paleta Principal

Use estas variaveis como base:

```css
:root {
  /* Barra superior / fundo principal */
  --topbar-dark: #00525C;
  --topbar-mid: #006D73;
  --topbar-light: #008184;

  /* Verde ativo / destaque */
  --green-active: #39C66B;
  --green-soft: #62C96C;
  --green-title: #00A783;

  /* Azul esverdeado dos botoes */
  --button-teal: #087B7D;
  --button-teal-light: #15908A;
  --button-teal-dark: #055B62;

  /* Molduras e sombras */
  --frame-black: #11120F;
  --shadow-dark: rgba(0, 0, 0, 0.45);
  --border-soft: #D7E3E1;

  /* Cards quase brancos / fundo claro */
  --card-bg: #EAF7F6;
  --card-blue-soft: #DFF3F2;
  --panel-bg: #DCEDEA;

  /* Cinzas */
  --gray-icon: #8E948C;
  --gray-toggle: #7F847D;
  --gray-text: #2B2B2B;

  /* Ouro / moedas / medalhas */
  --gold: #D39A3A;
  --gold-light: #F2B544;
  --bronze: #A96A35;

  /* Textos */
  --text-dark: #111111;
  --text-muted: #3A3A3A;
}
```

## Gradientes Recomendados

Aplicar estes gradientes nos elementos equivalentes:

```css
.header,
.topbar,
.navbar {
  background: linear-gradient(180deg, #006D73 0%, #00525C 100%);
}

.panel-title,
.section-title-bar {
  background: linear-gradient(180deg, #00A783 0%, #007C76 100%);
}

.primary-button,
.btn-primary {
  background: linear-gradient(180deg, #15908A 0%, #087B7D 100%);
}

.card,
.panel,
.profile-box,
.stats-box {
  background: #EAF7F6;
  border: 1px solid #D7E3E1;
  box-shadow: 0 4px 10px rgba(0, 0, 0, 0.25);
}
```

## Mapeamento Visual

### Barra superior

Usar:

- Fundo principal: `--topbar-mid`
- Parte mais escura: `--topbar-dark`
- Destaques ativos: `--green-active`
- Texto: branco ou `#F4F7F6`

Exemplo:

```css
background: linear-gradient(180deg, var(--topbar-mid), var(--topbar-dark));
```

### Menu ativo

Usar:

- Texto ativo: `--green-soft`
- Linha inferior ativa: `--green-active`

### Botoes principais

Usar:

- Fundo: gradiente de `--button-teal-light` para `--button-teal`
- Hover: `--button-teal-dark`
- Texto: branco

### Cards e paineis internos

Usar:

- Fundo: `--card-bg`
- Variação levemente azulada: `--card-blue-soft`
- Borda: `--border-soft`
- Sombra: `rgba(0, 0, 0, 0.25)`

### Titulo de painel

Usar:

- Fundo: gradiente de `--green-title` para `--button-teal`
- Texto: branco ou quase branco

### Icones de conquistas e status

Usar:

- Inativo: `--gray-icon`
- Ativo verde: `--green-active`
- Medalha/moeda: `--gold` e `--gold-light`
- Bronze: `--bronze`

### Toggles

Usar:

- Ligado: `--green-active`
- Desligado: `--gray-toggle`
- Bolinha interna: branco ou `#F4F7F6`

### Textos

Usar:

- Texto principal: `--text-dark`
- Texto secundario: `--text-muted`
- Texto sobre fundo escuro: branco ou `#F4F7F6`

## Cores Mais Importantes

Priorizar estes tons caso o sistema tenha poucos tokens de tema:

```css
#00525C
#006D73
#087B7D
#39C66B
#D39A3A
#8E948C
#EAF7F6
```

## Resultado Esperado

A interface deve ficar com identidade visual de jogo educacional, usando azul esverdeado como base, verde para destaque/atividade, dourado para recompensas e cards claros para leitura.

O resultado nao deve parecer uma landing page, mas sim um painel funcional de aluno, com visual organizado e consistente.

