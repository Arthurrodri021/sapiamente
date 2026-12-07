# Decisões de Produto

## Nome do produto

**Sapiamente** (definido em 2026-07-15).

O nome é aplicado apenas nas superfícies **visíveis ao usuário** (UI, título/aba, landing, e-mails
transacionais, telas de auth). Os nomes **técnicos** permanentes seguem neutros e não acoplam a marca —
pacotes Java (`com.platform.*`), tabelas e módulos continuam sem "sapiamente"/"answer", conforme a
recomendação original abaixo, para não travar refactors futuros.

Recomendação (mantida): evitar codificar o nome final em domínio, pacote Java e schema.
- internos: usar `study-platform`, `exam-platform` ou `simulados`;
- domínio de produção: ainda pendente (ver "Decisões pendentes").

## Público inicial

Estudantes que querem praticar com simulados, acompanhar desempenho e melhorar preparação acadêmica.

O primeiro recorte será ENEM, mas o sistema deve ser genérico o bastante para crescer para outros tipos de prova.

## Tipo de prova inicial

Inicialmente:
- ENEM.

Futuro:
- vestibulares;
- concursos;
- OAB;
- residência;
- provas escolares;
- simulados personalizados;
- provas criadas por instituições.

## Criação de questões

No MVP, questões serão recebidas via upload.

O fluxo ideal é:
- upload do arquivo;
- extração do conteúdo;
- identificação de enunciado, alternativas, gabarito, imagens e fórmulas;
- revisão por admin ou revisor;
- publicação.

No futuro, a IA pode ajudar a:
- classificar questões;
- sugerir explicações;
- revisar alternativas;
- detectar duplicidade;
- gerar questões novas com supervisão humana.

## Admin e professor

O MVP deve nascer com abertura para admin e professor, mesmo que a primeira versão não exponha todas as telas.

Roles sugeridas:
- `STUDENT`: aluno;
- `ADMIN`: administração geral;
- `CONTENT_REVIEWER`: revisão de questões;
- `TEACHER`: professor ou criador de turmas;
- `PREMIUM`: usuário com assinatura ativa, caso seja modelado por role.

Recomendação: assinatura paga deve ser preferencialmente controlada por plano/assinatura, não apenas por role.

## IA no MVP

O primeiro MVP não terá IA real.

Deve existir apenas estrutura preparada:
- módulo futuro;
- contratos internos;
- cards mockados;
- pontos de integração;
- separação clara para evitar acoplamento.

## Infraestrutura definida

- VPS: Hostinger
- Banco: PostgreSQL no Neon
- Storage de imagens: Cloudflare R2 + CDN
- Frontend web: Cloudflare Pages
- Gateway de e-mail transacional: **Brevo** (via interface interna `EmailProvider`)
- Design system: documentado em `DESIGN_SYSTEM.md`

## Banco de dados

O banco final será relacional com PostgreSQL.

Como outra pessoa cuidará da modelagem, o desenvolvimento pode seguir com:
- Java Records para requests e responses;
- contratos de API;
- mocks;
- migrations provisórias;
- documentação de entidades esperadas.

Entidades prováveis:
- usuários;
- roles;
- planos;
- assinaturas;
- pagamentos;
- tipos de prova;
- provas/simulados;
- questões;
- alternativas;
- imagens/assets;
- tentativas;
- respostas;
- notas;
- progresso;
- conquistas.

## App mobile

O produto terá um aplicativo mobile desenvolvido em Flutter após o MVP web estar estável.

Decisões tomadas:
- tecnologia: Flutter;
- arquitetura: Clean Architecture com BLoC ou Riverpod;
- momento de início: após MVP web (Fase 4+), quando as APIs estiverem em produção;
- o app consome os mesmos endpoints REST do backend — nenhum contrato duplicado;
- único endpoint adicional necessário: `POST /api/users/me/push-token` para notificações push.

Fora do MVP do app:
- modo offline completo;
- biometria;
- widget de streak na home screen.

## Decisões pendentes

- gateway final de pagamento;
- preço dos planos;
- limites do plano gratuito;
- se haverá professor no MVP visual;
- formato exato dos uploads;
- estratégia final de correção ENEM;
- regra de publicação de questões;
- política de revisão de conteúdo;
- domínio e identidade visual.
