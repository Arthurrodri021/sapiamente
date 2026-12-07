import { LeagueCardComponent } from '../../shared/components/league-card/league-card.component';
import { Component, OnInit, inject, signal, computed } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { DashboardService } from './dashboard.service';
import { AuthService } from '../../core/services/auth.service';
import { DashboardData } from './dashboard.model';
import { NotificationService } from '../../core/services/notification.service';
import { RoletaService } from '../roleta/roleta.service';
import { UserService } from '../../core/services/user.service';
import { ReviewService } from '../../core/services/review.service';
import { ReviewSummary } from '../../core/models/review.model';
import { LottieIconComponent } from '../../shared/components/lottie-icon/lottie-icon.component';
import { TrailComponent, TrailLevel } from '../../shared/components/trail/trail.component';
import { MascotLoaderComponent } from '../../shared/components/mascot-loader/mascot-loader.component';
import { RfComboComponent, RfComboOption } from '../../shared/components/rf-combo/rf-combo.component';
import { AdSlotComponent } from '../../shared/components/ad-slot/ad-slot.component';
import pkg from '../../../../package.json';
import { AD_SLOTS } from '../../core/config/ad-slots';

/** Trilha em andamento exibida no card "Continuar trilha" (null = estado vazio). */
interface ResumeInfo {
  trilhaId: string;
  name: string;
  remaining: number;
  progress: number;
}

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink, LottieIconComponent, TrailComponent, MascotLoaderComponent, RfComboComponent, AdSlotComponent, LeagueCardComponent],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.scss',
})
export class DashboardComponent implements OnInit {
  /** Ids dos blocos do AdSense (vazio = placeholder) — ver core/config/ad-slots.ts. */
  protected readonly adSlots = AD_SLOTS;
  data = signal<DashboardData | null>(null);

  /** Versão atual do sistema (lida do package.json — sincroniza com o bump de versão). */
  protected readonly appVersion = pkg.version;

  /** Continuar trilha: alimentado pelas trilhas da Roleta (sessão ativa ou em progresso). */
  resume = signal<ResumeInfo | null>(null);
  private resumeLoaded = signal(false);

  /** Resumo da fila "Revisar meus erros" (vencidas + total) para o card de entrada. */
  reviewSummary = signal<ReviewSummary | null>(null);

  private notify = inject(NotificationService);
  private roletaService = inject(RoletaService);
  private userService = inject(UserService);
  private reviewService = inject(ReviewService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);

  /** Catálogo de seções (módulos) para o seletor da Trilha de progresso. */
  sections = signal<{ id: string; label: string; available: boolean }[]>([]);
  /** Trocando de seção (evita cliques repetidos). */
  changingSection = signal(false);
  /** Seção de estudo atual (do payload do dashboard). '' = Todas. */
  currentSection = computed<string>(() => this.data()?.sectionId ?? '');
  /** Opções do filtro de módulo: "Todas" + seções; sem conteúdo recebem 🔒 (não selecionável). */
  sectionOptions = computed<RfComboOption[]>(() => [
    { value: '', label: 'Todas' },
    ...this.sections().map(s => ({ value: s.id, label: s.available ? s.label : `${s.label} 🔒` })),
  ]);

  /** Level-up vindo da Roleta (?levelup=1): a trilha celebra o avanço. */
  celebrate = signal(false);

  constructor(private dashboardService: DashboardService, private auth: AuthService) {}

  get isFreePlan(): boolean {
    // Usa o plano RESOLVIDO pelo servidor (payload do dashboard) — não o auth.currentUser(),
    // cujo plan é hardcoded 'FREE' (o JWT não carrega o plano). Só 'free' vê anúncio; premium não.
    const plan = this.data()?.user?.plan;
    return !plan || String(plan).toLowerCase() === 'free';
  }

  ngOnInit(): void {
    if (this.route.snapshot.queryParamMap.get('levelup') === '1') {
      this.celebrate.set(true);
      this.router.navigate([], { queryParams: {}, replaceUrl: true });
    }

    this.loadDashboard();

    // Catálogo de seções (módulos) para o seletor da Trilha (silencioso se falhar).
    this.userService.getSections().subscribe({
      next: s => this.sections.set(s ?? []),
      error: () => {},
    });

    // Card "Revisar meus erros": contagem da fila de revisão (silencioso se falhar).
    this.reviewService.getSummary().subscribe({
      next: s => this.reviewSummary.set(s),
      error: () => {},
    });

    // Agregação no front (Handoff Início §4): a retomada vem das trilhas da Roleta.
    this.roletaService.getTrilhas().subscribe({
      next: trilhas => {
        const active = trilhas.find(t => !t.locked && t.hasActiveSession)
          ?? trilhas.find(t => !t.locked && t.progressPercent > 0 && t.progressPercent < 100);
        if (active) {
          const progress = Math.round(active.progressPercent);
          const remaining = Math.max(0, Math.round(((100 - progress) / 100) * active.questionCount));
          this.resume.set({ trilhaId: active.id, name: active.name, remaining, progress });
        }
        this.resumeLoaded.set(true);
      },
      error: () => this.resumeLoaded.set(true), // sem trilhas → estado vazio honesto
    });
  }

  /** Níveis da jornada = trilhas jogáveis (PD-3.1) para o componente de trilha. */
  journey = computed<TrailLevel[]>(() =>
    (this.data()?.trail ?? []).map(node => ({
      label: node.label,
      emoji: node.emoji,
      unlockXp: node.unlockXp,
      trilhaId: node.code,
    })));

  /** XP total (dado do dashboard) — alimenta os subníveis e o estado ao vivo da trilha. */
  trailXp = computed<number>(() => this.data()?.user?.xp ?? 0);

  /** (Re)carrega o dashboard (trilha isolada pela seção atual). */
  private loadDashboard(): void {
    this.dashboardService.getDashboard().subscribe({
      next: d => this.data.set(d),
      error: () => this.notify.error('Não foi possível carregar o dashboard. Tente recarregar a página.'),
    });
  }

  /** Troca o módulo de estudo: grava a seção e recarrega a Trilha de progresso isolada. */
  changeSection(id: string): void {
    if (this.changingSection() || id === this.currentSection()) return;
    // '' = Todas (limpa o filtro). Módulo real sem conteúdo fica bloqueado (não é selecionável).
    if (id !== '' && !this.sections().find(s => s.id === id)?.available) return;
    this.changingSection.set(true);
    this.userService.setSection(id).subscribe({
      next: () => {
        this.changingSection.set(false);
        this.loadDashboard();          // trilha reflete a nova seção
        this.resume.set(null);         // a retomada pode mudar de seção
        this.resumeLoaded.set(false);
        this.roletaService.getTrilhas().subscribe({
          next: trilhas => {
            const active = trilhas.find(t => !t.locked && t.hasActiveSession)
              ?? trilhas.find(t => !t.locked && t.progressPercent > 0 && t.progressPercent < 100);
            if (active) {
              const progress = Math.round(active.progressPercent);
              const remaining = Math.max(0, Math.round(((100 - progress) / 100) * active.questionCount));
              this.resume.set({ trilhaId: active.id, name: active.name, remaining, progress });
            }
            this.resumeLoaded.set(true);
          },
          error: () => this.resumeLoaded.set(true),
        });
      },
      error: () => {
        this.changingSection.set(false);
        this.notify.error('Não foi possível trocar o módulo. Tente novamente.');
      },
    });
  }

  /** Clique num nó da trilha → abre a Trilha jogável. */
  goTrilha(_trilhaId: string): void {
    this.router.navigate(['/trilha']);
  }

  get showEmptyResume(): boolean {
    return this.resumeLoaded() && this.resume() === null;
  }

  firstName(full: string): string {
    return (full ?? '').split(/\s+/)[0] || 'Estudante';
  }

  /** Frase de incentivo com o próximo nível (Handoff §2①). */
  greetSub(d: DashboardData): string {
    if (d.user.xpToNextLevel > 0) {
      return `Faltam ${d.user.xpToNextLevel} XP para o Nível ${d.user.level + 1} — bora lá!`;
    }
    return 'Nível máximo alcançado — mantenha a ofensiva!';
  }

  /** Recorde de ofensiva (nunca menor que a atual). */
  streakRecord(d: DashboardData): number {
    return Math.max(d.user.longestStreak ?? 0, d.user.streakDays);
  }
}
