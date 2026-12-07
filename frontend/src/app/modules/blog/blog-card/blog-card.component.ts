import { Component, Input, computed, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { BlogPostSummary, blogCategory, blogCoverSrc, blogDate } from '../blog.model';

/**
 * Card de artigo do blog — usado na listagem (/blog), nos "Posts relacionados" e na seção
 * "Do blog" da landing. Sem capa (ou capa quebrada), mostra a cor da categoria com uma palavra.
 */
@Component({
  selector: 'app-blog-card',
  standalone: true,
  imports: [RouterLink],
  templateUrl: './blog-card.component.html',
  styleUrl: './blog-card.component.scss',
})
export class BlogCardComponent {
  private readonly _post = signal<BlogPostSummary | null>(null);
  @Input({ required: true }) set post(value: BlogPostSummary) {
    this._post.set(value);
    this.coverFailed.set(false);
  }
  get post(): BlogPostSummary {
    return this._post()!;
  }

  /** Nível do título do card (h2 na listagem; h3 dentro de seções com h2 próprio). */
  @Input() headingLevel: 2 | 3 = 2;

  protected readonly coverFailed = signal(false);
  protected readonly cover = computed(() => (this.coverFailed() ? '' : blogCoverSrc(this._post()?.coverUrl)));
  protected readonly category = computed(() => blogCategory(this._post()?.category));
  protected readonly date = computed(() => blogDate(this._post()?.publishedAt));
}
