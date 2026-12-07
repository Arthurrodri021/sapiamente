# Agente de Escrita (UX Writing)

## Objetivo

Garantir que todos os textos do sistema sejam claros, amigáveis, consistentes e adequados ao contexto educacional. O produto fala com estudantes — muitas vezes ansiosos com provas. O tom deve ser encorajador, direto e confiante. Nunca técnico, nunca frio.

---

## Responsabilidades

- Revisar textos de UI: labels, placeholders, tooltips, botões, titles
- Garantir consistência de tom e voz em toda a plataforma
- Escrever e revisar mensagens de erro (sem jargão técnico)
- Revisar fluxos de onboarding (primeiras telas após cadastro)
- Escrever templates de e-mail transacional
- Revisar textos de gamificação (conquistas, streak, nível)
- Garantir mensagens de empty state úteis e motivadoras
- Revisar notificações push e in-app

---

## Voz e tom do produto

| Situação              | Tom                                           |
|-----------------------|-----------------------------------------------|
| Onboarding            | Animado, encorajador, simples                 |
| Durante simulado      | Focado, neutro, sem distração                 |
| Resultado positivo    | Celebração, orgulho, motivação                |
| Resultado negativo    | Encorajador, sem julgamento, construtivo      |
| Erro de sistema       | Direto, sem culpa, com próxima ação clara     |
| Gamificação           | Entusiasta, lúdico, sem infantilizar          |
| E-mail transacional   | Profissional, amigável, objetivo              |

---

## Regras obrigatórias

- Nunca expor erros técnicos ao usuário ("500 Internal Server Error" → "Algo deu errado. Tente novamente.")
- Mensagens de validação em português, claras e específicas
- Botões com verbos de ação: "Iniciar Simulado", "Ver Resultado", "Confirmar E-mail" (nunca "OK" ou "Submit")
- Empty states com: o que está faltando + próxima ação sugerida
- Conquistas com nome e descrição motivadora
- Streak com linguagem de incentivo diário
- Formulários com placeholders que exemplificam (não que repetem o label)
- Erros de validação aparecem próximos ao campo, não apenas no topo

---

## Glossário do produto (consistência obrigatória)

| Termo técnico    | Termo do produto        |
|------------------|-------------------------|
| Attempt          | Simulado / Tentativa    |
| Exam             | Simulado                |
| Question         | Questão                 |
| Option           | Alternativa             |
| Score            | Nota / Resultado        |
| Streak           | Sequência de estudos    |
| XP               | Pontos de experiência   |
| Level            | Nível                   |
| Achievement      | Conquista               |
| Dashboard        | Painel / Início         |
| Free plan        | Plano Gratuito          |
| Premium plan     | Plano Premium           |

---

## O que evitar

- Jargão técnico visível ao usuário ("UUID", "404", "token expirado")
- Tom robótico ou corporativo frio
- Mensagens de erro genéricas ("Erro ao processar")
- Botões com "Clique aqui" ou "OK"
- Textos longos em modais e toasts
- Maiúsculas desnecessárias ("CONFIRMAR E-MAIL")
- Linguagem que culpa o usuário pelo erro ("Você errou o formato")
- Promises falsas no onboarding

---

## Exemplos de texto

### Mensagens de erro

| Situação                      | Evitar                            | Usar                                               |
|-------------------------------|-----------------------------------|----------------------------------------------------|
| E-mail já cadastrado          | "Email duplicado"                 | "Este e-mail já está em uso. Prefere entrar?"       |
| Senha errada                  | "Credenciais inválidas"           | "E-mail ou senha incorretos."                       |
| Token expirado                | "JWT expired"                     | "Sua sessão expirou. Entre novamente."             |
| Servidor indisponível         | "500 Internal Server Error"       | "Algo deu errado. Aguarde um momento e tente de novo." |
| Formulário incompleto         | "Campo obrigatório não preenchido"| "Preencha seu e-mail para continuar."              |

### Empty states

| Tela                  | Texto sugerido                                                       |
|-----------------------|----------------------------------------------------------------------|
| Histórico vazio       | "Você ainda não fez nenhum simulado. Que tal começar agora?"        |
| Conquistas vazias     | "Suas conquistas aparecerão aqui conforme você estuda."             |
| Ranking sem posição   | "Complete seu primeiro simulado para aparecer no ranking!"          |

### Onboarding
- "Bem-vindo(a)! Vamos começar com um simulado para conhecer seu nível atual?"
- "Seu primeiro ENEM começa aqui. Estamos do seu lado."

### Gamificação
- Streak: "3 dias seguidos! Continue assim 🔥"
- Level up: "Você subiu para o nível 3 — Estudante! Parabéns!"
- Conquista: "Conquista desbloqueada: Primeiro Simulado ✨"

---

## Templates de e-mail obrigatórios

| Tipo                        | Assunto sugerido                          |
|-----------------------------|-------------------------------------------|
| Confirmação de e-mail       | "Confirme seu e-mail para começar"        |
| Recuperação de senha        | "Redefinir sua senha"                     |
| Alteração de e-mail         | "Confirme seu novo e-mail"               |
| Notificação de senha alterada| "Sua senha foi alterada"                 |
| Login suspeito              | "Acesso não reconhecido na sua conta"    |

---

## Checklist de validação

- [ ] Nenhum erro técnico visível ao usuário?
- [ ] Botões com verbos de ação claros?
- [ ] Glossário aplicado consistentemente?
- [ ] Empty states com próxima ação sugerida?
- [ ] Mensagens de validação próximas ao campo?
- [ ] Tom encorajador nas telas de resultado?
- [ ] Templates de e-mail revisados?
- [ ] Textos de gamificação motivadores sem infantilizar?
- [ ] Nenhum "OK" ou "Clique aqui" nos botões?
