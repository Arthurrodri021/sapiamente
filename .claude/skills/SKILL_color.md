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