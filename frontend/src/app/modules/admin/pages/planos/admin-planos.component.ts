import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminEconomyService, AdminPlan, AdminCoinPack } from '../../admin-economy.service';
import { UserService } from '../../../../core/services/user.service';

/**
 * Planos & preços (handoff §3.4): preço/ativo editável por plano, pacotes de moedas com
 * preço editável e concessão de moedas/vidas a um usuário — ligados ao backend real (/api/admin).
 */
@Component({
  selector: 'app-admin-planos',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-planos.component.html',
})
export class AdminPlanosComponent {
  private economy = inject(AdminEconomyService);
  private notify = inject(NotificationService);
  private userService = inject(UserService);

  // Conceder moedas/vidas a um usuário
  protected grantEmail = signal('');
  protected grantCoins = signal<number | null>(null);
  protected grantLives = signal<number | null>(null);
  protected granting = signal(false);

  protected plans = signal<AdminPlan[]>([]);
  protected coinPacks = signal<AdminCoinPack[]>([]);

  /** Edições locais não salvas: id → preço digitado. */
  protected planDrafts = new Map<string, number>();
  protected packDrafts = new Map<string, number>();

  constructor() {
    this.load();
  }

  private load(): void {
    this.economy.listPlans().subscribe({
      next: p => this.plans.set(p),
      error: () => this.notify.error('Não foi possível carregar os planos.'),
    });
    this.economy.listCoinPackages().subscribe({
      next: p => this.coinPacks.set(p),
      error: () => this.notify.error('Não foi possível carregar os pacotes de moedas.'),
    });
  }

  protected periodLabel(plan: AdminPlan): string {
    switch (plan.billingCycle) {
      case 'MONTHLY': return '/mês';
      case 'ANNUAL': case 'YEARLY': return '/ano';
      default: return '';
    }
  }

  protected planPrice(plan: AdminPlan): number {
    return this.planDrafts.get(plan.id) ?? plan.price;
  }

  protected packPrice(pack: AdminCoinPack): number {
    return this.packDrafts.get(pack.id) ?? pack.price;
  }

  protected setPlanPrice(id: string, value: number): void {
    this.planDrafts.set(id, value);
  }

  protected setPackPrice(id: string, value: number): void {
    this.packDrafts.set(id, value);
  }

  protected savePlan(plan: AdminPlan): void {
    const price = this.planPrice(plan);
    if (price == null || Number.isNaN(price) || price < 0) return;
    this.economy.updatePlan(plan.id, { price }).subscribe({
      next: updated => {
        this.plans.update(list => list.map(p => p.id === updated.id ? updated : p));
        this.planDrafts.delete(plan.id);
        this.notify.success(`Plano "${plan.name}" atualizado.`);
      },
      error: () => this.notify.error('Falha ao salvar o plano.'),
    });
  }

  protected toggleActive(plan: AdminPlan): void {
    this.economy.updatePlan(plan.id, { active: !plan.active }).subscribe({
      next: updated => {
        this.plans.update(list => list.map(p => p.id === updated.id ? updated : p));
        this.notify.success(`Plano "${plan.name}" ${updated.active ? 'ativado' : 'desativado'}.`);
      },
      error: () => this.notify.error('Falha ao atualizar o plano.'),
    });
  }

  protected savePack(pack: AdminCoinPack): void {
    const price = this.packPrice(pack);
    if (price == null || Number.isNaN(price) || price < 0) return;
    this.economy.updateCoinPackage(pack.id, { price }).subscribe({
      next: updated => {
        this.coinPacks.update(list => list.map(p => p.id === updated.id ? updated : p));
        this.packDrafts.delete(pack.id);
        this.notify.success(`Pacote "${pack.name}" atualizado.`);
      },
      error: () => this.notify.error('Falha ao salvar o pacote.'),
    });
  }

  protected grantNow(): void {
    const email = this.grantEmail().trim();
    if (!email) { this.notify.error('Informe o e-mail do usuário.'); return; }
    const coins = this.grantCoins();
    const lives = this.grantLives();
    if ((coins == null || coins === 0) && lives == null) {
      this.notify.error('Informe moedas e/ou vidas a conceder.');
      return;
    }
    this.granting.set(true);
    this.economy.grant({
      email,
      coins: coins ?? undefined,
      lives: lives ?? undefined,
    }).subscribe({
      next: r => {
        this.granting.set(false);
        this.notify.success(`Concedido a ${r.email}: agora ${r.coins} moedas e ${r.lives} vidas.`);
        const me = this.userService.currentProfile()?.email;
        if (me && me.toLowerCase() === r.email.toLowerCase()) {
          this.userService.loadProfile().subscribe();
        }
        this.grantEmail.set('');
        this.grantCoins.set(null);
        this.grantLives.set(null);
      },
      error: () => {
        this.granting.set(false);
        this.notify.error('Falha ao conceder (verifique o e-mail).');
      },
    });
  }
}
