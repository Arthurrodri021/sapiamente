import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminCouponsService } from '../../admin-coupons.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { Cupom, CupomTipo } from '../../admin.models';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';

/** Tipos de benefício: rótulo, unidade do valor e como exibir na tabela. */
export const CUPOM_TIPOS: { id: CupomTipo; label: string; unit: string; hint: string }[] = [
  { id: 'DISCOUNT', label: 'Desconto no plano', unit: '% de desconto', hint: 'Aplicado ao assinar um plano pago.' },
  { id: 'COINS', label: 'Moedas', unit: 'moedas', hint: 'Creditadas no saldo ao resgatar na Loja.' },
  { id: 'PREMIUM_DAYS', label: 'Dias de Premium', unit: 'dias', hint: 'Premium de cortesia com expiração (estende se já houver cortesia).' },
  { id: 'HEARTS', label: 'Corações', unit: 'corações', hint: 'Só plano Free (Premium já é ilimitado).' },
  { id: 'FREE_SIMULADO', label: 'Simulados grátis', unit: 'simulados', hint: 'Vouchers que isentam o custo em moedas do simulado.' },
];

interface CupomForm {
  code: string;
  type: CupomTipo;
  value: number | null;
  maxUses: number | null;
  validUntil: string;
}

const EMPTY_FORM: CupomForm = { code: '', type: 'DISCOUNT', value: null, maxUses: null, validUntil: '' };

/** Cupons (handoff §3.7): formulário de criação + tabela com status e remoção. */
@Component({
  selector: 'app-admin-cupons',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-cupons.component.html',
})
export class AdminCuponsComponent implements OnInit {
  private couponsApi = inject(AdminCouponsService);
  private notify = inject(NotificationService);

  protected cupons = signal<Cupom[]>([]);
  protected loading = signal(true);
  protected loadError = signal(false);
  protected saving = signal(false);
  protected form = signal<CupomForm>({ ...EMPTY_FORM });
  protected readonly tipos = CUPOM_TIPOS;

  // ── Filtro/busca da lista (só exibição, client-side) ──
  protected readonly statusChips = [
    { id: '', label: 'Todos' }, { id: 'ativo', label: 'Ativos' },
    { id: 'esgotado', label: 'Esgotados' }, { id: 'expirado', label: 'Expirados' },
  ] as const;
  protected statusFilter = signal<'' | 'ativo' | 'esgotado' | 'expirado'>('');
  protected query = signal('');
  protected visibleCupons = computed(() => {
    const st = this.statusFilter();
    const q = this.query().trim().toUpperCase();
    return this.cupons().filter(c =>
      (!st || this.statusOf(c).label === st) && (!q || c.code.toUpperCase().includes(q)));
  });
  protected chipCount(id: string): number {
    return id ? this.cupons().filter(c => this.statusOf(c).label === id).length : this.cupons().length;
  }

  protected tipoInfo(t: CupomTipo) {
    return CUPOM_TIPOS.find(x => x.id === t) ?? CUPOM_TIPOS[0];
  }

  /** Texto do benefício para a tabela (ex.: "10% de desconto", "100 moedas"). */
  protected benefitLabel(c: Cupom): string {
    return `${c.value} ${this.tipoInfo(c.type).unit}`;
  }

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.loadError.set(false);
    this.couponsApi.list().subscribe({
      next: list => {
        this.cupons.set(list);
        this.loading.set(false);
      },
      error: () => {
        this.loadError.set(true);
        this.loading.set(false);
      },
    });
  }

  protected canCreate = computed(() => {
    const f = this.form();
    return !this.saving()
      && f.code.trim().length >= 3
      && f.value !== null && f.value > 0 && (f.type !== 'DISCOUNT' || f.value <= 100)
      && f.maxUses !== null && f.maxUses > 0
      && f.validUntil !== '';
  });

  protected updateForm<K extends keyof CupomForm>(key: K, value: CupomForm[K]): void {
    this.form.update(f => ({ ...f, [key]: value }));
  }

  protected create(): void {
    if (!this.canCreate()) return;
    const f = this.form();
    this.saving.set(true);
    this.couponsApi.create({
      code: f.code.trim(),
      type: f.type,
      value: f.value!,
      maxUses: f.maxUses!,
      validUntil: f.validUntil,
    }).subscribe({
      next: created => {
        this.cupons.update(list => [created, ...list]);
        this.form.set({ ...EMPTY_FORM });
        this.saving.set(false);
        this.notify.success(`Cupom ${created.code} criado.`);
      },
      error: err => {
        this.saving.set(false);
        this.notify.error(err?.status === 409
          ? 'Já existe um cupom com esse código.'
          : 'Não foi possível criar o cupom. Tente novamente.');
      },
    });
  }

  protected remove(cupom: Cupom): void {
    this.couponsApi.remove(cupom.code).subscribe({
      next: () => {
        this.cupons.update(list => list.filter(c => c.code !== cupom.code));
        this.notify.success(`Cupom ${cupom.code} removido.`);
      },
      error: () => this.notify.error('Não foi possível remover o cupom. Tente novamente.'),
    });
  }

  /** Status do cupom: esgotado > expirado > ativo. Avalia a data a cada chamada
   *  (a detecção de mudanças do template) para não congelar na criação do componente. */
  protected statusOf(cupom: Cupom): { label: string; cls: string } {
    if (cupom.used >= cupom.maxUses) return { label: 'esgotado', cls: 'inativo' };
    const today = new Date().toISOString().slice(0, 10);
    if (cupom.validUntil < today) return { label: 'expirado', cls: 'cancelado' };
    return { label: 'ativo', cls: 'ativo' };
  }
}
