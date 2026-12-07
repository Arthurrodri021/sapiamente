import { Component, DestroyRef, ElementRef, OnDestroy, OnInit, PLATFORM_ID, ViewChild, computed, inject, signal } from '@angular/core';
import { DOCUMENT, isPlatformBrowser } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Meta, Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { BlogService } from '../blog.service';
import {
  BlogPostDetail, BlogPostSummary, authorInitials, blogCategory, blogCoverSrc, blogDate,
} from '../blog.model';
import { BlogHeading, renderMarkdown } from '../blog-markdown';
import { BlogCardComponent } from '../blog-card/blog-card.component';
import { blogAdsGate } from '../blog-ads';
import { scrollPageToTop } from '../blog-scroll';
import { AuthService } from '../../../core/services/auth.service';
import { MascotLoaderComponent } from '../../../shared/components/mascot-loader/mascot-loader.component';
import { ShareButtonsComponent } from '../../../shared/components/share-buttons/share-buttons.component';
import { AdSlotComponent } from '../../../shared/components/ad-slot/ad-slot.component';
import { AD_SLOTS } from '../../../core/config/ad-slots';

const SITE = 'https://sapiamente.com';
const BRAND = 'Sapiamente';
const JSONLD_ID = 'blog-post-jsonld';
/** Metas de imagem/tipo trocadas no artigo e restauradas ao sair (baseline do index.html). */
const RESTORED_META = [
  'property="og:type"', 'property="og:image"', 'property="og:image:width"',
  'property="og:image:height"', 'property="og:image:alt"', 'name="twitter:image"',
];

/** Artigo do blog (/blog/:slug) — público. SEO/OG/JSON-LD vêm do próprio post. */
@Component({
  selector: 'app-blog-post',
  standalone: true,
  imports: [RouterLink, BlogCardComponent, MascotLoaderComponent, ShareButtonsComponent, AdSlotComponent],
  templateUrl: './blog-post.component.html',
  styleUrl: './blog-post.component.scss',
})
export class BlogPostComponent implements OnInit, OnDestroy {
  private api = inject(BlogService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private auth = inject(AuthService);
  private title = inject(Title);
  private meta = inject(Meta);
  private doc = inject(DOCUMENT);
  private destroyRef = inject(DestroyRef);
  // SSG/AdSense: enhanceProse manipula o DOM vivo (NodeList.forEach) e o MathJax — só no browser.
  // No prerender o HTML do artigo já sai pronto; a melhoria (âncoras/typeset) roda ao hidratar no cliente.
  private isBrowser = isPlatformBrowser(inject(PLATFORM_ID));

  @ViewChild('prose') private proseRef?: ElementRef<HTMLElement>;

  protected readonly adSlots = AD_SLOTS;
  protected readonly showAds = blogAdsGate();
  protected readonly isLoggedIn = this.auth.isAuthenticated();

  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly notFound = signal(false);
  protected readonly post = signal<BlogPostDetail | null>(null);
  protected readonly related = signal<BlogPostSummary[]>([]);
  protected readonly coverFailed = signal(false);

  private readonly rendered = computed(() => renderMarkdown(this.post()?.content));
  protected readonly html = computed(() => this.rendered().html);
  protected readonly headings = computed<BlogHeading[]>(() => this.rendered().headings);
  /** Títulos já numerados ("1. Calendário") dispensam os números da lista do sumário. */
  protected readonly tocNumbered = computed(() =>
    this.headings().length > 0 && this.headings().every(h => /^\d+[.)]\s/.test(h.text)));

  protected readonly cover = computed(() => (this.coverFailed() ? '' : blogCoverSrc(this.post()?.coverUrl)));
  protected readonly category = computed(() => blogCategory(this.post()?.category));
  protected readonly date = computed(() => blogDate(this.post()?.publishedAt));
  protected readonly initials = computed(() => authorInitials(this.post()?.authorName));
  protected readonly shareUrl = computed(() => `${SITE}/blog/${this.post()?.slug ?? ''}`);

  private slug = '';
  private savedMeta = new Map<string, string | null>();

  ngOnInit(): void {
    RESTORED_META.forEach(sel => this.savedMeta.set(sel, this.meta.getTag(sel)?.content ?? null));
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params => {
      const next = params.get('slug') ?? '';
      // Clique num "post relacionado" reaproveita o componente: volta ao topo do novo artigo.
      if (this.slug && next !== this.slug) scrollPageToTop();
      this.slug = next;
      this.load();
    });
  }

  ngOnDestroy(): void {
    this.doc.getElementById(JSONLD_ID)?.remove();
    this.savedMeta.forEach((content, sel) => {
      const [attr, value] = sel.replace(/"/g, '').split('=');
      if (content === null) this.meta.removeTag(sel);
      else this.meta.updateTag({ [attr]: value, content });
    });
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.notFound.set(false);
    this.related.set([]);
    this.coverFailed.set(false);

    this.api.get(this.slug).subscribe({
      next: post => {
        this.post.set(post);
        this.loading.set(false);
        this.applySeo(post);
        this.api.related(post.slug, 3).subscribe({
          next: list => this.related.set(list ?? []),
          error: () => this.related.set([]),
        });
        if (this.isBrowser) setTimeout(() => this.enhanceProse());
      },
      error: err => {
        this.loading.set(false);
        this.post.set(null);
        if (err?.status === 404) {
          this.notFound.set(true);
          this.title.setTitle(`Artigo não encontrado · ${BRAND}`);
          this.meta.updateTag({ name: 'robots', content: 'noindex, follow' });
        } else {
          this.error.set(true);
        }
      },
    });
  }

  /** Rola até a seção do sumário (sem mexer na URL/rota). */
  protected goToHeading(id: string): void {
    this.doc.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  /** Links internos do corpo (href="/...") navegam pelo router, sem recarregar a página. */
  protected onProseClick(event: MouseEvent): void {
    const link = (event.target as HTMLElement | null)?.closest('a');
    const href = link?.getAttribute('href') ?? '';
    if (!link || link.target === '_blank' || event.ctrlKey || event.metaKey || event.shiftKey) return;
    if (href.startsWith('#')) {
      event.preventDefault();
      this.goToHeading(href.slice(1));
    } else if (href.startsWith('/') && !href.startsWith('//')) {
      event.preventDefault();
      this.router.navigateByUrl(href);
    }
  }

  /** Âncoras dos h2 (o sanitizer do Angular remove `id` do HTML) + fórmulas no MathJax. */
  private enhanceProse(): void {
    const root = this.proseRef?.nativeElement;
    if (!root) return;
    const ids = this.headings();
    root.querySelectorAll('h2').forEach((h, i) => { if (ids[i]) h.id = ids[i].id; });
    if (root.querySelector('.bp-math')) {
      (window as unknown as { MathJax?: { typesetPromise?: (els?: HTMLElement[]) => void } })
        .MathJax?.typesetPromise?.([root]);
    }
  }

  private applySeo(post: BlogPostDetail): void {
    const url = `${SITE}/blog/${post.slug}`;
    const pageTitle = `${post.seoTitle || post.title} · ${BRAND}`;
    const description = post.seoDescription || post.excerpt || `${post.title} — Blog da Sapiamente.`;
    // OG/JSON-LD exigem URL absoluta: capa local (/assets/...) ganha o domínio do site.
    const cover = blogCoverSrc(post.coverUrl);
    const image = cover.startsWith('/') ? `${SITE}${cover}` : cover;

    this.title.setTitle(pageTitle);
    this.meta.updateTag({ name: 'description', content: description });
    this.meta.updateTag({ name: 'robots', content: 'index, follow' });
    this.meta.updateTag({ property: 'og:type', content: 'article' });
    this.meta.updateTag({ property: 'og:title', content: pageTitle });
    this.meta.updateTag({ property: 'og:description', content: description });
    this.meta.updateTag({ property: 'og:url', content: url });
    this.meta.updateTag({ name: 'twitter:title', content: pageTitle });
    this.meta.updateTag({ name: 'twitter:description', content: description });
    if (image) {
      this.meta.updateTag({ property: 'og:image', content: image });
      this.meta.updateTag({ property: 'og:image:alt', content: post.title });
      this.meta.removeTag('property="og:image:width"');
      this.meta.removeTag('property="og:image:height"');
      this.meta.updateTag({ name: 'twitter:image', content: image });
    }
    this.setCanonical(url);

    const jsonLd: Record<string, unknown> = {
      '@context': 'https://schema.org',
      '@type': 'BlogPosting',
      headline: post.title,
      description,
      mainEntityOfPage: url,
      datePublished: post.publishedAt,
      dateModified: post.updatedAt ?? post.publishedAt,
      author: { '@type': 'Person', name: post.authorName || 'Equipe Sapiamente' },
      publisher: { '@type': 'Organization', name: BRAND, url: SITE },
    };
    if (image) jsonLd['image'] = image;

    let script = this.doc.getElementById(JSONLD_ID) as HTMLScriptElement | null;
    if (!script) {
      script = this.doc.createElement('script');
      script.type = 'application/ld+json';
      script.id = JSONLD_ID;
      this.doc.head.appendChild(script);
    }
    // "<" escapado: o texto do autor nunca fecha a tag <script>.
    script.textContent = JSON.stringify(jsonLd).replace(/</g, '\\u003c');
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
