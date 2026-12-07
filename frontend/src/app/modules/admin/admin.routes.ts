import { Routes } from '@angular/router';
import { AdminLayoutComponent } from './layout/admin-layout.component';
import { ADMIN_PAGE_STORAGE_KEY, VALID_PAGES } from './admin-pages';

export const ADMIN_ROUTES: Routes = [
  {
    path: '',
    component: AdminLayoutComponent,
    children: [
      {
        path: '',
        pathMatch: 'full',
        redirectTo: () => {
          const stored = localStorage.getItem(ADMIN_PAGE_STORAGE_KEY);
          return stored && (VALID_PAGES as string[]).includes(stored) ? stored : 'dashboard';
        },
      },
      {
        path: 'dashboard',
        loadComponent: () =>
          import('./pages/dashboard/admin-dashboard.component').then(m => m.AdminDashboardComponent),
        title: 'Admin · Visão geral',
      },
      {
        path: 'provas',
        loadComponent: () =>
          import('./pages/provas/admin-provas.component').then(m => m.AdminProvasComponent),
        title: 'Admin · Inserir provas',
      },
      {
        path: 'provas/:provaId/revisar',
        loadComponent: () =>
          import('./pages/provas/admin-prova-revisar.component').then(m => m.AdminProvaRevisarComponent),
        title: 'Admin · Revisar prova',
      },
      {
        path: 'editar-provas',
        loadComponent: () =>
          import('./pages/editar-provas/admin-editar-provas.component').then(m => m.AdminEditarProvasComponent),
        title: 'Admin · Editar provas',
      },
      {
        path: 'metricas-provas',
        loadComponent: () =>
          import('./pages/metricas-provas/admin-metricas-provas.component').then(m => m.AdminMetricasProvasComponent),
        title: 'Admin · Métricas de provas',
      },
      {
        path: 'jsontri',
        loadComponent: () =>
          import('./pages/json-tri/admin-json-tri.component').then(m => m.AdminJsonTriComponent),
        title: 'Admin · JSON x TRI ENEM',
      },
      {
        path: 'conteudo',
        loadComponent: () =>
          import('./pages/conteudo/admin-conteudo.component').then(m => m.AdminConteudoComponent),
        title: 'Admin · Questões reportadas',
      },
      {
        path: 'roleta',
        loadComponent: () =>
          import('./pages/roleta/admin-roleta.component').then(m => m.AdminRoletaComponent),
        title: 'Admin · Trilha',
      },
      {
        path: 'planos',
        loadComponent: () =>
          import('./pages/planos/admin-planos.component').then(m => m.AdminPlanosComponent),
        title: 'Admin · Planos & preços',
      },
      {
        path: 'usuarios',
        loadComponent: () =>
          import('./pages/usuarios/admin-usuarios.component').then(m => m.AdminUsuariosComponent),
        title: 'Admin · Usuários',
      },
      {
        path: 'cupons',
        loadComponent: () =>
          import('./pages/cupons/admin-cupons.component').then(m => m.AdminCuponsComponent),
        title: 'Admin · Cupons',
      },
      {
        path: 'desafios',
        loadComponent: () =>
          import('./pages/desafios/admin-desafios.component').then(m => m.AdminDesafiosComponent),
        title: 'Admin · Desafios',
      },
      {
        path: 'powerups',
        loadComponent: () =>
          import('./pages/powerups/admin-powerups.component').then(m => m.AdminPowerUpsComponent),
        title: 'Admin · Power-ups',
      },
      {
        path: 'blog',
        loadComponent: () =>
          import('./pages/blog/admin-blog.component').then(m => m.AdminBlogComponent),
        title: 'Admin · Blog',
      },
      {
        path: 'datas-provas',
        loadComponent: () =>
          import('./pages/datas-provas/admin-datas-provas.component').then(m => m.AdminDatasProvasComponent),
        title: 'Admin · Datas de prova',
      },
      {
        path: 'mensagens',
        loadComponent: () =>
          import('./pages/mensagens/admin-mensagens.component').then(m => m.AdminMensagensComponent),
        title: 'Admin · Fale Conosco',
      },
      {
        path: 'anuncios',
        loadComponent: () =>
          import('./pages/anuncios/admin-anuncios.component').then(m => m.AdminAnunciosComponent),
        title: 'Admin · Anúncios',
      },
      {
        path: 'dificuldades',
        loadComponent: () =>
          import('./pages/dificuldades/admin-dificuldades.component').then(m => m.AdminDificuldadesComponent),
        title: 'Admin · Onde os alunos erram',
      },
      {
        path: 'conversao',
        loadComponent: () =>
          import('./pages/conversao/admin-conversao.component').then(m => m.AdminConversaoComponent),
        title: 'Admin · Conversão Premium',
      },
      {
        path: 'sistema',
        loadComponent: () =>
          import('./pages/sistema/admin-sistema.component').then(m => m.AdminSistemaComponent),
        title: 'Admin · Saúde do sistema',
      },
      {
        path: 'config',
        loadComponent: () =>
          import('./pages/config/admin-config.component').then(m => m.AdminConfigComponent),
        title: 'Admin · Configurações',
      },
    ],
  },
];
