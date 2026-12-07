import { AdminPageId } from './admin.models';

/** Chave de persistência da última página visitada (handoff §3.1). */
export const ADMIN_PAGE_STORAGE_KEY = 'answer-admin-page';

/**
 * Fonte ÚNICA das páginas do admin: seção (grupo da navegação), título e descrição curta.
 * Usada no cabeçalho de página/navegação (layout) e na validação de rota (admin.routes).
 * Adicionar/renomear uma página é feito só aqui.
 */
export const PAGE_INFO: Record<AdminPageId, { section: string; title: string; description: string }> = {
  dashboard:         { section: 'Geral',    title: 'Visão geral',          description: 'Saúde do sistema e números do negócio num só lugar.' },
  provas:            { section: 'Conteúdo', title: 'Inserir provas',       description: 'Envie o arquivo da prova, ajuste os dados, revise e publique.' },
  'editar-provas':   { section: 'Conteúdo', title: 'Editar provas',        description: 'Todas as provas do sistema, inclusive as seedadas.' },
  'metricas-provas': { section: 'Conteúdo', title: 'Métricas de provas',   description: 'Acessos, usuários distintos e desempenho por prova.' },
  jsontri:           { section: 'Conteúdo', title: 'JSON × TRI ENEM',      description: 'Cruze o JSON da prova com os microdados do INEP.' },
  conteudo:          { section: 'Conteúdo', title: 'Questões reportadas',  description: 'Fila de moderação das denúncias feitas pelos alunos.' },
  roleta:            { section: 'Conteúdo', title: 'Trilha',               description: 'Trilhas curadas, trilhas por disciplina e métricas de jogo.' },
  powerups:          { section: 'Conteúdo', title: 'Power-ups',            description: 'Catálogo de power-ups sorteados na Trilha.' },
  'datas-provas':    { section: 'Conteúdo', title: 'Datas de prova',       description: 'Datas das provas (ENEM, FUVEST…) para a contagem regressiva e os lembretes dos alunos.' },
  blog:              { section: 'Conteúdo', title: 'Blog',                 description: 'Artigos do blog público: escrever, agendar e publicar.' },
  usuarios:          { section: 'Negócio',  title: 'Usuários',             description: 'Contas, planos, status e cortesias.' },
  planos:            { section: 'Negócio',  title: 'Planos & preços',      description: 'Preço e disponibilidade dos planos e pacotes de moedas.' },
  cupons:            { section: 'Negócio',  title: 'Cupons',               description: 'Cupons de desconto e seus resgates.' },
  desafios:          { section: 'Negócio',  title: 'Desafios',             description: 'Metas diárias e semanais com recompensa.' },
  mensagens:         { section: 'Negócio',  title: 'Fale Conosco',         description: 'Mensagens de contato e respostas por e-mail.' },
  anuncios:          { section: 'Negócio',  title: 'Anúncios',             description: 'Blocos de anúncio na web e no app.' },
  dificuldades:      { section: 'Inteligência', title: 'Onde os alunos erram', description: 'Disciplinas e questões com menor acerto, pegadinhas e dificuldade desalinhada.' },
  conversao:         { section: 'Inteligência', title: 'Conversão Premium',    description: 'Da conta criada ao pagamento: onde os alunos param e o que separa quem paga.' },
  sistema:           { section: 'Sistema',  title: 'Saúde do sistema',     description: 'Endpoints, status HTTP, pool do banco, memória e logs.' },
  config:            { section: 'Sistema',  title: 'Configurações',        description: 'Parâmetros de gamificação, economia e recursos.' },
};

/** IDs de página válidos, derivados de PAGE_INFO (sem segunda lista para manter em sincronia). */
export const VALID_PAGES = Object.keys(PAGE_INFO) as AdminPageId[];
