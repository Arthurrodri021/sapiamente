import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminUsersService } from '../../admin-users.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminUser, AdminUserPlan, AdminUserPlatform, UserFilters } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

const EMPTY_FILTERS: UserFilters = { q: '', status: 'todos', plan: 'todos', payFrom: '', payTo: '', platform: 'todos' };

/** Rótulos e ícones (Material Icons) da plataforma de acesso. */
export const PLATFORM_LABELS: Record<AdminUserPlatform, string> = {
  app: 'Aplicativo', web_mobile: 'Web celular', web_desktop: 'Web desktop',
};
export const PLATFORM_ICONS: Record<AdminUserPlatform, string> = {
  app: 'phone_iphone', web_mobile: 'smartphone', web_desktop: 'computer',
};

/** Rótulos dos planos exibidos no admin. */
export const PLAN_LABELS: Record<AdminUserPlan, string> = {
  free: 'Gratuito', pro: 'Pro Mensal', anual: 'Pro Anual',
};

/**
 * Usuários (handoff §3.5): filtros (busca, status, plano, intervalo de data de
 * pagamento) + modal "Alterar plano" com motivo obrigatório (auditoria).
 * A alteração é manual e NÃO dispara cobrança.
 */
@Component({
  selector: 'app-admin-usuarios',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-usuarios.component.html',
})
export class AdminUsuariosComponent implements OnInit {
  private usersApi = inject(AdminUsersService);
  private notify = inject(NotificationService);

  protected readonly planLabels = PLAN_LABELS;
  protected readonly statusOptions = ['todos', 'ativo', 'pendente', 'inativo', 'cancelado'] as const;
  protected readonly planOptions = ['todos', 'free', 'pro', 'anual'] as const;
  protected readonly platformOptions = ['todos', 'app', 'web_mobile', 'web_desktop'] as const;
  protected readonly platformLabels = PLATFORM_LABELS;
  protected readonly platformIcons = PLATFORM_ICONS;

  /** Outras plataformas além da mais recente (ex.: "também: Web desktop"). */
  protected otherPlatforms(user: AdminUser): string {
    return (user.platforms ?? []).slice(1).map(p => PLATFORM_LABELS[p]).join(', ');
  }

  /** Tempo relativo do último acesso (ex.: 'há 3 dias'). */
  protected timeAgo(iso: string): string {
    const min = Math.floor((Date.now() - new Date(iso).getTime()) / 60_000);
    if (min < 15) return 'agora há pouco';
    if (min < 60) return `há ${min} min`;
    const h = Math.floor(min / 60);
    if (h < 24) return `há ${h} h`;
    const d = Math.floor(h / 24);
    if (d < 30) return d === 1 ? 'há 1 dia' : `há ${d} dias`;
    const m = Math.floor(d / 30);
    return m < 12 ? (m === 1 ? 'há 1 mês' : `há ${m} meses`) : 'há mais de 1 ano';
  }

  protected filters = signal<UserFilters>({ ...EMPTY_FILTERS });

  // ── Dados do backend ──
  protected users = signal<AdminUser[]>([]);
  protected loading = signal(true);
  protected loadError = signal(false);

  protected filtered = computed(() => filterUsers(this.users(), this.filters()));

  /** Cadastros por origem (todos os usuários carregados), da origem que mais trouxe gente para a que menos. */
  protected originSummary = computed(() => {
    const counts = new Map<string, number>();
    for (const u of this.users()) {
      const label = originLabel(u);
      counts.set(label, (counts.get(label) ?? 0) + 1);
    }
    return [...counts.entries()]
      .map(([label, count]) => ({ label, count }))
      .sort((a, b) => b.count - a.count);
  });

  protected readonly originLabel = originLabel;

  /** Linha de detalhe da origem: meio · campanha (ou o site de referência). */
  protected originDetail(user: AdminUser): string {
    const parts = [user.signupMedium, user.signupCampaign].filter(Boolean);
    if (user.signupSource && user.signupReferrer) parts.push(`via ${user.signupReferrer}`);
    return parts.join(' · ');
  }

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.loadError.set(false);
    this.usersApi.list().subscribe({
      next: list => {
        this.users.set(list);
        this.loading.set(false);
      },
      error: () => {
        this.loadError.set(true);
        this.loading.set(false);
      },
    });
  }

  protected hasActiveFilters = computed(() => {
    const f = this.filters();
    return f.q !== '' || f.status !== 'todos' || f.plan !== 'todos' || f.payFrom !== '' || f.payTo !== ''
      || (f.platform ?? 'todos') !== 'todos';
  });

  // ── Modal "Alterar plano" ──
  protected modalUser = signal<AdminUser | null>(null);
  protected modalPlan = signal<AdminUserPlan>('free');
  protected modalReason = signal('');
  protected modalExpires = signal('');   // 'YYYY-MM-DD' — cortesia (só planos pagos)
  protected saving = signal(false);

  // ── Modal "Alterar status" ──
  protected statusUser = signal<AdminUser | null>(null);
  protected statusValue = signal<'ativo' | 'inativo'>('ativo');
  protected statusReason = signal('');
  protected statusSaving = signal(false);

  /** Contagem por status para os chips de filtro (só exibição). */
  protected statusCount(s: string): number {
    return s === 'todos' ? this.users().length : this.users().filter(u => u.status === s).length;
  }

  protected updateFilter<K extends keyof UserFilters>(key: K, value: UserFilters[K]): void {
    this.filters.update(f => ({ ...f, [key]: value }));
  }

  protected clearFilters(): void {
    this.filters.set({ ...EMPTY_FILTERS });
  }

  protected openModal(user: AdminUser): void {
    this.modalUser.set(user);
    this.modalPlan.set(user.plan);
    this.modalReason.set('');
    this.modalExpires.set(defaultExpiry());
  }

  protected closeModal(): void {
    if (this.saving()) return;
    this.modalUser.set(null);
  }

  protected canApply = computed(() => {
    const user = this.modalUser();
    if (!user || this.modalReason().trim().length < 5) return false;
    // Plano pago: sempre aplicável (re-concede com nova expiração/cortesia).
    // Free: só se a conta ainda não estiver no free.
    return this.modalPlan() !== 'free' || user.plan !== 'free';
  });

  protected applyPlanChange(): void {
    const user = this.modalUser();
    if (!user || !this.canApply()) return;

    this.saving.set(true);
    const targetPlan = this.modalPlan();
    // Expiração só vale para plano pago; vazio => acesso sem expiração.
    const expiresAt = targetPlan !== 'free' ? (this.modalExpires() || undefined) : undefined;

    this.usersApi.changePlan(user.id, targetPlan, this.modalReason().trim(), expiresAt)
      .subscribe({
        next: updated => {
          this.users.update(list => list.map(u => (u.id === updated.id ? updated : u)));
          this.saving.set(false);
          this.modalUser.set(null);
          this.notify.success(`Plano de ${user.name} alterado para ${this.planLabels[targetPlan]}.`);
        },
        error: () => {
          this.saving.set(false);
          this.notify.error('Não foi possível alterar o plano. Tente novamente.');
        },
      });
  }

  // ── Status da conta ──
  protected openStatusModal(user: AdminUser): void {
    this.statusUser.set(user);
    // Pré-seleciona inativo só quando a conta já está suspensa; senão, ativo.
    this.statusValue.set(user.status === 'inativo' ? 'inativo' : 'ativo');
    this.statusReason.set('');
  }

  protected closeStatusModal(): void {
    if (this.statusSaving()) return;
    this.statusUser.set(null);
  }

  protected canApplyStatus = computed(() => {
    const user = this.statusUser();
    if (!user) return false;
    const current = user.status === 'inativo' ? 'inativo' : 'ativo';
    return this.statusValue() !== current;
  });

  protected applyStatusChange(): void {
    const user = this.statusUser();
    if (!user || !this.canApplyStatus()) return;

    this.statusSaving.set(true);
    const target = this.statusValue();

    this.usersApi.changeStatus(user.id, target, this.statusReason().trim() || undefined)
      .subscribe({
        next: updated => {
          this.users.update(list => list.map(u => (u.id === updated.id ? updated : u)));
          this.statusSaving.set(false);
          this.statusUser.set(null);
          this.notify.success(
            target === 'inativo'
              ? `Conta de ${user.name} suspensa (login bloqueado).`
              : `Conta de ${user.name} reativada.`);
        },
        error: () => {
          this.statusSaving.set(false);
          this.notify.error('Não foi possível alterar o status. Tente novamente.');
        },
      });
  }

  protected initials(name: string): string {
    const parts = name.trim().split(/\s+/);
    return ((parts[0]?.[0] ?? '') + (parts[1]?.[0] ?? '')).toUpperCase();
  }
}

/** Rótulo da origem do cadastro: utm_source, senão o site de referência, senão "Direto". */
export function originLabel(user: AdminUser): string {
  return user.signupSource || user.signupReferrer || 'Direto';
}

/** Data padrão de expiração da cortesia: hoje + 30 dias, em 'YYYY-MM-DD'. */
export function defaultExpiry(daysAhead = 30): string {
  const d = new Date();
  d.setDate(d.getDate() + daysAhead);
  return d.toISOString().slice(0, 10);
}

/**
 * Filtro dos usuários (handoff §3.5): busca por nome/e-mail; status; plano;
 * datas comparadas como string 'YYYY-MM-DD'; usuários sem pagamento ('—') são
 * excluídos quando há filtro de data ativo.
 */
export function filterUsers(users: AdminUser[], f: UserFilters): AdminUser[] {
  const q = f.q.trim().toLowerCase();
  const hasDateFilter = f.payFrom !== '' || f.payTo !== '';

  return users.filter(u => {
    if (q && ![u.name, u.email, u.signupSource, u.signupCampaign, u.signupReferrer]
      .some(v => v?.toLowerCase().includes(q))) return false;
    if (f.status !== 'todos' && u.status !== f.status) return false;
    if (f.plan !== 'todos' && u.plan !== f.plan) return false;
    if (f.platform && f.platform !== 'todos' && !(u.platforms ?? []).includes(f.platform)) return false;
    if (hasDateFilter) {
      if (u.pay === '—') return false;
      if (f.payFrom && u.pay < f.payFrom) return false;
      if (f.payTo && u.pay > f.payTo) return false;
    }
    return true;
  });
}
