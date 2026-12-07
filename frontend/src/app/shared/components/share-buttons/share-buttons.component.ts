import { Component, Input } from '@angular/core';
import { CommonModule } from '@angular/common';

type Network = 'whatsapp' | 'x' | 'telegram' | 'instagram';

/**
 * Botões de compartilhamento por rede (WhatsApp, X, Telegram, Instagram) + copiar.
 * Cada botão mostra o ícone da rede. Instagram não tem URL de share com texto — copiamos
 * o texto e abrimos o Instagram para o usuário colar.
 */
@Component({
  selector: 'app-share-buttons',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './share-buttons.component.html',
  styleUrl: './share-buttons.component.scss',
})
export class ShareButtonsComponent {
  /** Texto do feito a compartilhar (ex.: "Consegui 8 acertos na Trilha do Sapiamente!"). */
  @Input({ required: true }) text = '';
  /** URL a acompanhar o texto (default: origem do app). */
  @Input() url = '';
  /** Rótulo curto acima dos botões. */
  @Input() label = 'Compartilhar';

  protected copied = false;

  private shareUrl(): string {
    return this.url || (typeof window !== 'undefined' ? window.location.origin : '');
  }

  protected open(network: Network): void {
    if (network === 'instagram') {
      // Instagram não aceita share por URL com texto — copia o texto e abre o Instagram.
      this.copyText();
      window.open('https://www.instagram.com/', '_blank', 'noopener,noreferrer');
      return;
    }
    const text = encodeURIComponent(this.text);
    const url = encodeURIComponent(this.shareUrl());
    const links: Record<Exclude<Network, 'instagram'>, string> = {
      whatsapp: `https://wa.me/?text=${text}%20${url}`,
      x: `https://twitter.com/intent/tweet?text=${text}&url=${url}`,
      telegram: `https://t.me/share/url?url=${url}&text=${text}`,
    };
    window.open(links[network], '_blank', 'noopener,noreferrer');
  }

  protected copy(): void {
    this.copyText();
  }

  private copyText(): void {
    const full = `${this.text} ${this.shareUrl()}`.trim();
    navigator.clipboard?.writeText(full).then(() => {
      this.copied = true;
      setTimeout(() => (this.copied = false), 1800);
    }).catch(() => { /* clipboard indisponível */ });
  }
}
