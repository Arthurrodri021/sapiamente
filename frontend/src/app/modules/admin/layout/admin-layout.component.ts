import { Component, DOCUMENT, ElementRef, HostListener, computed, inject, signal, viewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { AuthService } from '../../../core/services/auth.service';
import { AdminReportsService } from '../admin-reports.service';
import { AdminMessagesService } from '../admin-messages.service';
import { ADMIN_PAGE_STORAGE_KEY, PAGE_INFO } from '../admin-pages';
import { AdminPageId } from '../admin.models';
import { environment } from '../../../../environments/environment';

interface NavItem {
  id: AdminPageId;
  label: string;
  icon: string;        // ligadura Material Symbols
  /** Fonte do badge dinâmico: 'reports' (reportadas) ou 'contact' (Fale Conosco pendente). */
  badge?: 'reports' | 'contact';
}

interface NavGroup {
  label: string;
  items: NavItem[];
}

type AdminTheme = 'dark' | 'light';

/** Chave de persistência do tema do painel (claro/escuro). */
export const ADMIN_THEME_STORAGE_KEY = 'sapiamente-admin-theme';

/** Fontes do admin — injetadas só quando o painel abre (o app do aluno não as carrega). */
const ADMIN_FONTS_HREF =
  'https://fonts.googleapis.com/css2?family=Lexend:wght@300;400;500;600;700' +
  '&family=JetBrains+Mono:wght@400;500;600&display=swap';
const ADMIN_ICONS_HREF =
  'https://fonts.googleapis.com/css2?family=Material+Symbols+Rounded:opsz,wght,FILL,GRAD@20..24,400,0..1,0&display=block';

@Component({
  selector: 'app-admin-layout',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './admin-layout.component.html',
})
export class AdminLayoutComponent {
  private router = inject(Router);
  private auth = inject(AuthService);
  private document = inject(DOCUMENT);
  protected reports = inject(AdminReportsService);
  protected messages = inject(AdminMessagesService);

  private searchInput = viewChild<ElementRef<HTMLInputElement>>('searchInput');

  /** Contagem do badge conforme a fonte do item ('reports' | 'contact'). */
  protected badgeCount(item: NavItem): number {
    if (item.badge === 'contact') return this.messages.count();
    if (item.badge === 'reports') return this.reports.count();
    return 0;
  }

  protected readonly envLabel = environment.production ? 'Produção' : 'Local';
  protected readonly isProd = environment.production;

  /** Navegação em 4 grupos (pílulas) → sub-abas. As rotas são as mesmas de antes. */
  protected readonly groups: NavGroup[] = [
    { label: 'Geral', items: [
      { id: 'dashboard', label: 'Visão geral', icon: 'space_dashboard' },
    ]},
    { label: 'Conteúdo', items: [
      { id: 'provas',          label: 'Inserir provas',      icon: 'upload_file' },
      { id: 'editar-provas',   label: 'Editar provas',       icon: 'edit_note' },
      { id: 'conteudo',        label: 'Questões reportadas', icon: 'flag', badge: 'reports' },
      { id: 'metricas-provas', label: 'Métricas de provas',  icon: 'bar_chart' },
      { id: 'jsontri',         label: 'JSON × TRI ENEM',     icon: 'join_inner' },
      { id: 'roleta',          label: 'Trilha',              icon: 'route' },
      { id: 'powerups',        label: 'Power-ups',           icon: 'bolt' },
      { id: 'blog',            label: 'Blog',                icon: 'article' },
      { id: 'datas-provas',    label: 'Datas de prova',      icon: 'event' },
    ]},
    { label: 'Negócio', items: [
      { id: 'usuarios',  label: 'Usuários',        icon: 'group' },
      { id: 'planos',    label: 'Planos & preços', icon: 'payments' },
      { id: 'cupons',    label: 'Cupons',          icon: 'confirmation_number' },
      { id: 'desafios',  label: 'Desafios',        icon: 'emoji_events' },
      { id: 'mensagens', label: 'Fale Conosco',    icon: 'mail', badge: 'contact' },
      { id: 'anuncios',  label: 'Anúncios',        icon: 'campaign' },
    ]},
    { label: 'Inteligência', items: [
      { id: 'dificuldades', label: 'Onde os alunos erram', icon: 'psychology' },
      { id: 'conversao',    label: 'Conversão Premium',    icon: 'trending_up' },
    ]},
    { label: 'Sistema', items: [
      { id: 'sistema', label: 'Saúde do sistema', icon: 'monitor_heart' },
      { id: 'config',  label: 'Configurações',    icon: 'settings' },
    ]},
  ];

  private currentPage = signal<AdminPageId>('dashboard');
  /** Sub-rota de revisão (/admin/provas/:id/revisar) — título próprio no cabeçalho. */
  private reviewing = signal(false);

  /** Páginas de tabela larga ocupam a largura total da tela (com respiro nas bordas). */
  private static readonly WIDE_PAGES: AdminPageId[] = ['usuarios'];
  protected wide = computed(() => AdminLayoutComponent.WIDE_PAGES.includes(this.currentPage()));

  protected activeGroup = computed(() =>
    this.groups.find(g => g.label === PAGE_INFO[this.currentPage()].section) ?? this.groups[0]);

  protected pageHead = computed(() => {
    const info = PAGE_INFO[this.currentPage()];
    return this.reviewing()
      ? { section: info.section, title: 'Revisar prova', description: 'Edite metadados, questões, gabarito e status da prova.' }
      : info;
  });

  protected userName = computed(() => this.auth.currentUser()?.name ?? 'Administrador');
  protected userEmail = computed(() => this.auth.currentUser()?.email ?? '');
  protected userInitials = computed(() => {
    const parts = this.userName().trim().split(/\s+/);
    return ((parts[0]?.[0] ?? '') + (parts[1]?.[0] ?? '')).toUpperCase() || 'AD';
  });

  protected theme = signal<AdminTheme>(this.readTheme());
  protected menuOpen = signal(false);

  constructor() {
    this.loadAdminFonts();

    // Badges da navegação: fila de moderação + mensagens de Fale Conosco pendentes.
    this.reports.refreshCount();
    this.messages.refreshCount();

    // Persiste a página ativa (handoff §3.1: localStorage 'answer-admin-page').
    this.router.events.pipe(
      filter((e): e is NavigationEnd => e instanceof NavigationEnd),
      takeUntilDestroyed(),
    ).subscribe(e => {
      const path = e.urlAfterRedirects.split('?')[0];
      const page = path.split('/')[2] as AdminPageId | undefined;
      if (page && page in PAGE_INFO) {
        this.currentPage.set(page);
        this.reviewing.set(path.endsWith('/revisar'));
        localStorage.setItem(ADMIN_PAGE_STORAGE_KEY, page);
      }
      this.menuOpen.set(false);
    });
  }

  /** Clique na pílula de grupo → primeira página do grupo. */
  protected openGroup(group: NavGroup): void {
    this.router.navigate(['/admin', group.items[0].id]);
  }

  protected toggleTheme(): void {
    const next: AdminTheme = this.theme() === 'dark' ? 'light' : 'dark';
    this.theme.set(next);
    try { localStorage.setItem(ADMIN_THEME_STORAGE_KEY, next); } catch { /* storage indisponível */ }
  }

  protected toggleMenu(): void {
    this.menuOpen.update(v => !v);
  }

  /** Ctrl/Cmd + K → foca a busca do header. */
  @HostListener('document:keydown', ['$event'])
  protected onKeydown(ev: KeyboardEvent): void {
    if ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === 'k') {
      ev.preventDefault();
      this.searchInput()?.nativeElement.focus();
    }
    if (ev.key === 'Escape') this.menuOpen.set(false);
  }

  protected backToApp(): void {
    this.router.navigate(['/dashboard']);
  }

  private readTheme(): AdminTheme {
    try {
      return localStorage.getItem(ADMIN_THEME_STORAGE_KEY) === 'light' ? 'light' : 'dark';
    } catch {
      return 'dark';
    }
  }

  private loadAdminFonts(): void {
    const head = this.document?.head;
    if (!head) return;
    for (const [id, href] of [['adm-fonts', ADMIN_FONTS_HREF], ['adm-icons', ADMIN_ICONS_HREF]]) {
      if (this.document.getElementById(id)) continue;
      const link = this.document.createElement('link');
      link.id = id;
      link.rel = 'stylesheet';
      link.href = href;
      head.appendChild(link);
    }
  }
}
