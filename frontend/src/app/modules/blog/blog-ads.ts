import { computed, inject } from '@angular/core';
import { AuthService } from '../../core/services/auth.service';
import { ConsentService } from '../../core/services/consent.service';
import { UserService } from '../../core/services/user.service';

/**
 * Gate de anúncio do blog: só o plano gratuito vê, e só com cookies aceitos (ConsentService).
 * Visitante sem login conta como gratuito. Logado: espera o perfil carregar para não piscar
 * anúncio para quem é Premium. Chamar dentro do contexto de injeção (campo do componente).
 */
export function blogAdsGate() {
  const auth = inject(AuthService);
  const users = inject(UserService);
  const consent = inject(ConsentService);
  return computed(() => {
    if (!consent.adsAllowed()) return false;
    if (!auth.isAuthenticated()) return true;
    const plan = users.currentProfile()?.plan;
    return !!plan && String(plan).toLowerCase() === 'free';
  });
}
