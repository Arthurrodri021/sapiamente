import { DOCUMENT } from '@angular/common';
import { Injectable, inject } from '@angular/core';
import { RouterStateSnapshot, TitleStrategy, ActivatedRouteSnapshot } from '@angular/router';
import { Meta, Title } from '@angular/platform-browser';

/**
 * Estratégia de título que também mantém as meta tags de SEO por rota (description, canonical,
 * Open Graph, Twitter e robots). O `title` de cada rota vem do `app.routes.ts`; a descrição e o
 * `robots` opcionais vêm de `route.data` (`description`, `robots`). Espelha o baseline do index.html.
 */
@Injectable()
export class SeoTitleStrategy extends TitleStrategy {
  private readonly title = inject(Title);
  private readonly meta = inject(Meta);
  private readonly doc = inject(DOCUMENT);

  private static readonly BASE = 'https://sapiamente.com';
  private static readonly BRAND = 'Sapiamente';
  private static readonly DEFAULT_TITLE = 'Sapiamente — Domine o ENEM, vestibulares e concursos';
  private static readonly DEFAULT_DESC =
    'Sapiamente é a plataforma de simulados gamificada para ENEM, vestibulares e concursos: ' +
    'nota TRI na hora, trilhas de estudo, desafios e acompanhamento da sua evolução. Comece grátis.';

  override updateTitle(snapshot: RouterStateSnapshot): void {
    const routeTitle = this.buildTitle(snapshot);
    const fullTitle = routeTitle
      ? (routeTitle.includes(SeoTitleStrategy.BRAND) ? routeTitle : `${routeTitle} · ${SeoTitleStrategy.BRAND}`)
      : SeoTitleStrategy.DEFAULT_TITLE;
    this.title.setTitle(fullTitle);

    // Lê description/robots acumulando pelo caminho (o mais profundo prevalece).
    let route: ActivatedRouteSnapshot | null = snapshot.root;
    let description: string | undefined;
    let robots: string | undefined;
    while (route) {
      const data = route.data;
      if (data['description']) description = data['description'] as string;
      if (data['robots']) robots = data['robots'] as string;
      route = route.firstChild;
    }
    const desc = description ?? SeoTitleStrategy.DEFAULT_DESC;

    const path = this.doc.location?.pathname ?? '/';
    const url = SeoTitleStrategy.BASE + (path === '/' ? '/' : path.replace(/\/+$/, ''));

    this.meta.updateTag({ name: 'description', content: desc });
    this.meta.updateTag({ name: 'robots', content: robots ?? 'index, follow' });
    this.meta.updateTag({ property: 'og:title', content: fullTitle });
    this.meta.updateTag({ property: 'og:description', content: desc });
    this.meta.updateTag({ property: 'og:url', content: url });
    this.meta.updateTag({ name: 'twitter:title', content: fullTitle });
    this.meta.updateTag({ name: 'twitter:description', content: desc });
    this.setCanonical(url);
  }

  private setCanonical(url: string): void {
    let link = this.doc.querySelector("link[rel='canonical']") as HTMLLinkElement | null;
    if (!link) {
      link = this.doc.createElement('link');
      link.setAttribute('rel', 'canonical');
      this.doc.head.appendChild(link);
    }
    link.setAttribute('href', url);
  }
}
