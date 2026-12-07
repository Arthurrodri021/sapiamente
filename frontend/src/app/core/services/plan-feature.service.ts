import { Injectable } from '@angular/core';

/**
 * Controla acesso a features por plano no frontend.
 * Recebe o planId do AuthService (currentUser.plan).
 */
@Injectable({ providedIn: 'root' })
export class PlanFeatureService {

  hasUnlimitedExams(planId: string): boolean { return this.isPremium(planId); }
  hasFullHistory(planId: string): boolean { return this.isPremium(planId); }
  hasAdvancedDashboard(planId: string): boolean { return this.isPremium(planId); }
  hasSubjectAnalysis(planId: string): boolean { return this.isPremium(planId); }
  hasFullRanking(planId: string): boolean { return this.isPremium(planId); }
  showsAds(planId: string): boolean { return this.isFree(planId); }
  maxHistoryEntries(planId: string): number { return this.isPremium(planId) ? Infinity : 3; }

  private isPremium(planId: string): boolean {
    return planId === 'premium-monthly' || planId === 'premium-annual';
  }

  private isFree(planId: string): boolean {
    return !planId || planId === 'free';
  }
}
