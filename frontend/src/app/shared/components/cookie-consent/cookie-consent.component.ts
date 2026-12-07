import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ConsentService } from '../../../core/services/consent.service';

/**
 * Banner de consentimento de cookies (LGPD). Fixo no rodapé; aparece no primeiro acesso enquanto o
 * usuário não decide. "Aceitar" libera cookies não essenciais (anúncios/medição); "Rejeitar" mantém
 * só os essenciais. Montado na raiz (app), aparece em qualquer tela (landing, auth e app logado).
 */
@Component({
  selector: 'app-cookie-consent',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './cookie-consent.component.html',
  styleUrl: './cookie-consent.component.scss',
})
export class CookieConsentComponent {
  protected consent = inject(ConsentService);
}
