import { Component, DestroyRef, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { BlogService } from '../blog.service';
import { BLOG_CATEGORIES, BlogPostPage } from '../blog.model';
import { BlogCardComponent } from '../blog-card/blog-card.component';
import { blogAdsGate } from '../blog-ads';
import { scrollPageToTop } from '../blog-scroll';
import { MascotLoaderComponent } from '../../../shared/components/mascot-loader/mascot-loader.component';
import { AdSlotComponent } from '../../../shared/components/ad-slot/ad-slot.component';
import { AD_SLOTS } from '../../../core/config/ad-slots';

const PAGE_SIZE = 12;

/**
 * Listagem do blog (/blog) — pública. Estado na URL: ?categoria=&q=&page= (page começa em 1).
 * Com zero posts publicados (estado inicial em produção) mostra "Em breve", sem chips/paginação.
 */
@Component({
  selector: 'app-blog-list',
  standalone: true,
  imports: [FormsModule, BlogCardComponent, MascotLoaderComponent, AdSlotComponent],
  templateUrl: './blog-list.component.html',
  styleUrl: './blog-list.component.scss',
})
export class BlogListComponent implements OnInit {
  private api = inject(BlogService);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  private destroyRef = inject(DestroyRef);

  protected readonly categories = BLOG_CATEGORIES;
  protected readonly adSlots = AD_SLOTS;
  protected readonly showAds = blogAdsGate();

  protected readonly loading = signal(true);
  protected readonly error = signal(false);
  protected readonly data = signal<BlogPostPage | null>(null);

  protected readonly category = signal('');
  protected readonly q = signal('');
  protected readonly page = signal(1);
  /** Texto do campo de busca (só vira filtro ao enviar). */
  protected searchText = '';

  protected readonly hasFilters = computed(() => !!this.category() || !!this.q());
  /** Nenhum post publicado ainda (sem filtro e lista vazia). */
  protected readonly blogEmpty = computed(() =>
    !this.hasFilters() && (this.data()?.totalItems ?? 0) === 0 && this.page() === 1);

  /** Páginas exibidas na paginação (com reticências quando há muitas). */
  protected readonly pages = computed<(number | null)[]>(() => {
    const total = this.data()?.totalPages ?? 0;
    const current = this.page();
    if (total <= 7) return Array.from({ length: total }, (_, i) => i + 1);
    const set = new Set([1, total, current - 1, current, current + 1].filter(p => p >= 1 && p <= total));
    const sorted = [...set].sort((a, b) => a - b);
    const out: (number | null)[] = [];
    sorted.forEach((p, i) => {
      if (i > 0 && p - sorted[i - 1] > 1) out.push(null);
      out.push(p);
    });
    return out;
  });

  ngOnInit(): void {
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe(params => {
      const cat = params.get('categoria') ?? '';
      this.category.set(this.categories.some(c => c.id === cat) ? cat : '');
      this.q.set((params.get('q') ?? '').trim());
      this.searchText = this.q();
      const p = Number(params.get('page'));
      this.page.set(Number.isInteger(p) && p > 1 ? p : 1);
      this.load();
    });
  }

  protected load(): void {
    this.loading.set(true);
    this.error.set(false);
    this.api.list({ page: this.page() - 1, size: PAGE_SIZE, category: this.category(), q: this.q() })
      .subscribe({
        next: page => {
          this.data.set(page);
          this.loading.set(false);
        },
        error: () => {
          this.error.set(true);
          this.loading.set(false);
        },
      });
  }

  protected selectCategory(id: string): void {
    this.navigate({ categoria: id || null, page: null });
  }

  protected search(): void {
    this.navigate({ q: this.searchText.trim() || null, page: null });
  }

  protected clearFilters(): void {
    this.searchText = '';
    this.navigate({ categoria: null, q: null, page: null });
  }

  protected goToPage(p: number): void {
    if (p === this.page()) return;
    this.navigate({ page: p > 1 ? p : null });
    scrollPageToTop();
  }

  private navigate(params: Record<string, string | number | null>): void {
    this.router.navigate([], { relativeTo: this.route, queryParams: params, queryParamsHandling: 'merge' });
  }
}
