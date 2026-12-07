import { Routes } from '@angular/router';
import { authGuard } from './core/guards/auth.guard';
import { adminGuard } from './core/guards/admin.guard';
import { leaveExamGuard } from './core/guards/leave-exam.guard';
import { MainLayoutComponent } from './layout/main-layout/main-layout.component';

export const routes: Routes = [
  {
    // Landing pública (rota raiz). Usuário logado é redirecionado ao app pelo próprio componente.
    path: '',
    loadComponent: () =>
      import('./modules/landing/landing.component').then(m => m.LandingComponent),
    pathMatch: 'full',
    title: 'Sapiamente — Domine o ENEM, vestibulares e concursos',
    data: {
      description:
        'Simulados gamificados com nota TRI na hora, trilhas de estudo e desafios. Estude para ENEM, ' +
        'vestibulares e concursos e acompanhe sua evolução. Comece grátis na Sapiamente.',
    },
  },
  {
    // Trilha guest — amostra pública sem login (abre já numa trilha aleatória, 10 questões).
    path: 'trilha-demo',
    loadComponent: () =>
      import('./modules/experimente/guest-roleta.component').then(m => m.GuestRoletaComponent),
    title: 'Experimente uma trilha de questões grátis',
    data: {
      description:
        'Responda uma amostra de questões de ENEM, vestibulares e concursos sem precisar de cadastro. ' +
        'Experimente a trilha gamificada da Sapiamente.',
    },
  },
  // Compat: rota antiga /roleta-demo → /trilha-demo
  { path: 'roleta-demo', redirectTo: 'trilha-demo', pathMatch: 'full' },
  {
    // Login tardio: o MainLayout (topbar + nav) é montado para TODOS, inclusive visitantes sem
    // login — assim o visitante navega pelas páginas reais e só é levado ao login ao tentar uma
    // ação. O guard deixou de ficar no pai e passou a ser aplicado POR FILHO: só as páginas 100%
    // pessoais (dashboard, perfil, revisar) e as de prova em andamento exigem conta.
    path: '',
    component: MainLayoutComponent,
    // Sem valor de indexação na área logada; o robots.txt controla o que é indexável por path.
    data: { robots: 'noindex, follow' },
    children: [
      // ── Protegidas (exigem login; guard por filho, com returnUrl) ──────────────────────────
      {
        path: 'dashboard',
        canActivate: [authGuard],
        loadComponent: () =>
          import('./modules/dashboard/dashboard.component').then(m => m.DashboardComponent),
        title: 'Dashboard',
      },
      {
        path: 'perfil',
        canActivate: [authGuard],
        loadComponent: () =>
          import('./modules/perfil/perfil.component').then(m => m.PerfilComponent),
        title: 'Perfil',
      },
      {
        path: 'revisar',
        canActivate: [authGuard],
        loadComponent: () =>
          import('./modules/review/review.component').then(m => m.ReviewComponent),
        title: 'Revisar meus erros',
      },
      {
        path: 'simulados/execucao/:attemptId',
        canActivate: [authGuard],
        canDeactivate: [leaveExamGuard],
        loadComponent: () =>
          import('./modules/simulados/simulado-execucao/simulado-execucao.component')
            .then(m => m.SimuladoExecucaoComponent),
        title: 'Simulado em andamento',
      },
      {
        path: 'simulados/revisao/:attemptId',
        canActivate: [authGuard],
        loadComponent: () =>
          import('./modules/simulados/simulado-revisao/simulado-revisao.component')
            .then(m => m.SimuladoRevisaoComponent),
        title: 'Revisão do Simulado',
      },
      // ── Abertas (visitante vê a página real; ações levam ao login) ─────────────────────────
      {
        path: 'simulados',
        loadComponent: () =>
          import('./modules/simulados/simulados.component').then(m => m.SimuladosComponent),
        title: 'Simulados',
        data: { robots: 'index, follow' },
      },
      {
        path: 'trilha',
        loadComponent: () =>
          import('./modules/roleta/roleta.component').then(m => m.RoletaComponent),
        title: 'Trilha de Questões',
        data: { robots: 'index, follow' },
      },
      // Compat: rota antiga /roleta → /trilha
      { path: 'roleta', redirectTo: 'trilha', pathMatch: 'full' },
      {
        path: 'desafios',
        loadComponent: () =>
          import('./modules/desafios/desafios.component').then(m => m.DesafiosComponent),
        title: 'Desafios',
        data: { robots: 'index, follow' },
      },
      {
        path: 'planos',
        loadComponent: () =>
          import('./modules/planos/planos.component').then(m => m.PlanosComponent),
        title: 'Planos',
        data: { robots: 'index, follow' },
      },
      {
        path: 'ranking',
        loadComponent: () =>
          import('./modules/ranking/ranking.component').then(m => m.RankingComponent),
        title: 'Ranking',
        data: { robots: 'index, follow' },
      },
      {
        // Blog público: visitante lê sem login; logado lê dentro do layout (topbar/chips).
        path: 'blog',
        loadComponent: () =>
          import('./modules/blog/blog-list/blog-list.component').then(m => m.BlogListComponent),
        title: 'Blog — dicas de estudo, ENEM, vestibulares e concursos',
        data: {
          robots: 'index, follow',
          description:
            'Blog da Sapiamente: dicas de estudo, ENEM, vestibulares, concursos e novidades da ' +
            'plataforma para você estudar com estratégia.',
        },
      },
      {
        // Título/descrição/canonical/OG/JSON-LD do artigo são definidos pelo componente (vêm do post).
        path: 'blog/:slug',
        loadComponent: () =>
          import('./modules/blog/blog-post/blog-post.component').then(m => m.BlogPostComponent),
        title: 'Blog',
        data: {
          robots: 'index, follow',
          description: 'Artigo do Blog da Sapiamente.',
        },
      },
    ],
  },
  {
    // Área do Administrador — shell próprio, fora do MainLayout (handoff-admin.md §3).
    path: 'admin',
    canActivate: [adminGuard],
    data: { robots: 'noindex, nofollow' },
    loadChildren: () => import('./modules/admin/admin.routes').then(m => m.ADMIN_ROUTES),
  },
  {
    path: 'auth',
    children: [
      {
        path: 'login',
        loadComponent: () =>
          import('./modules/auth/login/login.component').then(m => m.LoginComponent),
        title: 'Entrar',
        data: { description: 'Acesse sua conta Sapiamente e continue seus estudos para ENEM, vestibulares e concursos.' },
      },
      {
        path: 'register',
        loadComponent: () =>
          import('./modules/auth/register/register.component').then(m => m.RegisterComponent),
        title: 'Criar conta grátis',
        data: {
          description:
            'Crie sua conta grátis na Sapiamente e comece a praticar com simulados gamificados de ENEM, ' +
            'vestibulares e concursos, com nota TRI na hora.',
        },
      },
      {
        path: 'forgot-password',
        loadComponent: () =>
          import('./modules/auth/forgot-password/forgot-password.component').then(m => m.ForgotPasswordComponent),
        title: 'Recuperar senha',
      },
      {
        path: 'reset-password',
        loadComponent: () =>
          import('./modules/auth/reset-password/reset-password.component').then(m => m.ResetPasswordComponent),
        title: 'Redefinir senha',
      },
      {
        path: 'confirm-email',
        loadComponent: () =>
          import('./modules/auth/confirm-email/confirm-email.component').then(m => m.ConfirmEmailComponent),
        title: 'Confirmar e-mail',
      },
      {
        path: 'confirm-email-change',
        loadComponent: () =>
          import('./modules/auth/confirm-email-change/confirm-email-change.component').then(m => m.ConfirmEmailChangeComponent),
        title: 'Confirmar alteração de e-mail',
      },
      {
        path: 'google/callback',
        loadComponent: () =>
          import('./modules/auth/google-callback/google-callback.component').then(m => m.GoogleCallbackComponent),
        title: 'Autenticando...',
      },
    ],
  },
  {
    path: 'fale-conosco',
    loadComponent: () =>
      import('./modules/contact/contact.component').then(m => m.ContactComponent),
    title: 'Fale Conosco',
    data: { description: 'Fale com a equipe Sapiamente: dúvidas, sugestões e suporte sobre a plataforma de simulados.' },
  },
  {
    path: 'termos',
    loadComponent: () =>
      import('./modules/legal/terms.component').then(m => m.TermsComponent),
    title: 'Termos de Uso',
    data: { description: 'Termos de Uso da Sapiamente: conta, planos, itens virtuais, rankings e regras de uso.' },
  },
  {
    path: 'privacidade',
    loadComponent: () =>
      import('./modules/legal/privacy.component').then(m => m.PrivacyComponent),
    title: 'Política de Privacidade',
    data: { description: 'Política de Privacidade da Sapiamente: quais dados coletamos, como usamos e seus direitos (LGPD).' },
  },
  {
    path: 'exclusao-conta',
    loadComponent: () =>
      import('./modules/legal/account-deletion.component').then(m => m.AccountDeletionComponent),
    title: 'Exclusão de Conta',
    data: { description: 'Como excluir sua conta Sapiamente e os dados associados, pelo app ou por canal público.' },
  },
  { path: '**', redirectTo: 'dashboard' },
];
