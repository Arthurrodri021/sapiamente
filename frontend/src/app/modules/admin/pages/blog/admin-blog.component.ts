import { Component, ElementRef, OnInit, ViewChild, computed, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { AdminBlogPayload, AdminBlogPost, AdminBlogService, AdminBlogStatus } from '../../admin-blog.service';
import { NotificationService } from '../../../../core/services/notification.service';
import { AdminSpinnerComponent } from '../../../../shared/components/admin-spinner/admin-spinner.component';
import { BLOG_CATEGORIES, blogCoverSrc, blogDate } from '../../../blog/blog.model';
import { headingId, renderMarkdown } from '../../../blog/blog-markdown';
import { BlogFrontMatterPost, parseBlogFrontMatter } from '../../../blog/blog-front-matter';

interface PostForm {
  title: string;
  slug: string;
  excerpt: string;
  content: string;
  coverUrl: string;
  category: string;
  tags: string;
  authorName: string;
  status: AdminBlogStatus;
  /** 'YYYY-MM-DDTHH:mm' (datetime-local, fuso do navegador) ou ''. */
  publishedAt: string;
  readingMinutes: number | null;
  seoTitle: string;
  seoDescription: string;
}

const EMPTY_FORM: PostForm = {
  title: '', slug: '', excerpt: '', content: '', coverUrl: '', category: 'dicas', tags: '',
  authorName: 'Equipe Sapiamente', status: 'DRAFT', publishedAt: '', readingMinutes: null,
  seoTitle: '', seoDescription: '',
};

const SLUG_RE = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
const STATUS_LABEL: Record<AdminBlogStatus, string> = {
  DRAFT: 'Rascunho', PUBLISHED: 'Publicado', SCHEDULED: 'Agendado',
};
const STATUS_TAG: Record<AdminBlogStatus, string> = {
  DRAFT: 'inativo', PUBLISHED: 'ativo', SCHEDULED: 'info',
};

/** ISO → valor de <input type="datetime-local"> no fuso do navegador. */
function toLocalInput(iso: string | null): string {
  if (!iso) return '';
  const d = new Date(iso);
  if (isNaN(d.getTime())) return '';
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

/**
 * Blog (admin): lista de artigos + editor (Markdown com pré-visualização lado a lado usando o
 * MESMO renderer do artigo público), capa no R2, SEO e publicação/agendamento.
 */
@Component({
  selector: 'app-admin-blog',
  standalone: true,
  imports: [CommonModule, FormsModule, AdminSpinnerComponent],
  templateUrl: './admin-blog.component.html',
  styleUrl: './admin-blog.component.scss',
})
export class AdminBlogComponent implements OnInit {
  private api = inject(AdminBlogService);
  private notify = inject(NotificationService);

  @ViewChild('preview') private previewRef?: ElementRef<HTMLElement>;
  @ViewChild('editorCard') private editorRef?: ElementRef<HTMLElement>;

  protected readonly categories = BLOG_CATEGORIES;
  protected readonly statusLabel = STATUS_LABEL;
  protected readonly statusTag = STATUS_TAG;
  protected readonly coverSrc = blogCoverSrc;
  protected readonly fmtDate = blogDate;

  protected readonly posts = signal<AdminBlogPost[]>([]);
  protected readonly loading = signal(true);
  protected readonly loadError = signal(false);
  protected readonly saving = signal(false);
  protected readonly uploading = signal(false);
  protected readonly editorOpen = signal(false);
  protected readonly editingId = signal<string | null>(null);
  protected readonly form = signal<PostForm>({ ...EMPTY_FORM });
  /** Slug editado à mão — para de seguir o título. */
  private slugTouched = false;
  private typesetTimer?: ReturnType<typeof setTimeout>;

  protected readonly previewHtml = computed(() => renderMarkdown(this.form().content).html);
  protected readonly wordCount = computed(() =>
    this.form().content.trim().split(/\s+/).filter(Boolean).length);
  protected readonly estimatedMinutes = computed(() => Math.max(1, Math.round(this.wordCount() / 200)));
  protected readonly slugValid = computed(() => SLUG_RE.test(this.form().slug));
  protected readonly needsDate = computed(() => this.form().status === 'SCHEDULED');

  protected readonly canSave = computed(() => {
    const f = this.form();
    if (this.saving() || this.uploading()) return false;
    if (f.title.trim().length < 3 || !this.slugValid()) return false;
    if (this.needsDate() && !f.publishedAt) return false;
    return true;
  });

  ngOnInit(): void {
    this.load();
  }

  protected load(): void {
    this.loading.set(true);
    this.loadError.set(false);
    this.api.list().subscribe({
      next: list => {
        this.posts.set(list);
        this.loading.set(false);
      },
      error: () => {
        this.loadError.set(true);
        this.loading.set(false);
      },
    });
  }

  protected updateForm<K extends keyof PostForm>(key: K, value: PostForm[K]): void {
    this.form.update(f => {
      const next = { ...f, [key]: value };
      if (key === 'title' && !this.slugTouched) {
        const title = String(value).trim();
        next.slug = title ? headingId(title).slice(0, 160).replace(/-+$/, '') : '';
      }
      return next;
    });
    if (key === 'content') this.scheduleTypeset();
  }

  protected updateSlug(value: string): void {
    this.slugTouched = true;
    this.form.update(f => ({ ...f, slug: value.trim().toLowerCase() }));
  }

  protected newPost(): void {
    this.editingId.set(null);
    this.slugTouched = false;
    this.form.set({ ...EMPTY_FORM });
    this.openEditor();
  }

  protected edit(p: AdminBlogPost): void {
    this.editingId.set(p.id);
    this.slugTouched = true;
    this.form.set({
      title: p.title,
      slug: p.slug,
      excerpt: p.excerpt ?? '',
      content: p.content ?? '',
      coverUrl: p.coverUrl ?? '',
      category: p.category,
      tags: p.tags.join(', '),
      authorName: p.authorName ?? '',
      status: p.status,
      publishedAt: toLocalInput(p.publishedAt),
      readingMinutes: p.readingMinutes,
      seoTitle: p.seoTitle ?? '',
      seoDescription: p.seoDescription ?? '',
    });
    this.openEditor();
  }

  protected closeEditor(): void {
    this.editorOpen.set(false);
    this.editingId.set(null);
    this.form.set({ ...EMPTY_FORM });
  }

  private openEditor(): void {
    this.editorOpen.set(true);
    this.scheduleTypeset();
    setTimeout(() => this.editorRef?.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'start' }));
  }

  /**
   * "Importar .md": lê um artigo com front matter (docs/blog/posts/*.md) e preenche o formulário.
   * Se o slug já existe, abre o artigo existente para ATUALIZAR (não cria duplicado).
   */
  protected onMarkdownSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    file.text().then(raw => {
      let post: BlogFrontMatterPost;
      try {
        post = parseBlogFrontMatter(raw);
      } catch (e) {
        this.notify.error(e instanceof Error ? e.message : 'Arquivo inválido.');
        return;
      }
      const existing = this.posts().find(p => p.slug === post.slug);
      const status = (['DRAFT', 'PUBLISHED', 'SCHEDULED'] as AdminBlogStatus[])
        .includes(post.status as AdminBlogStatus) ? post.status as AdminBlogStatus : 'PUBLISHED';
      this.editingId.set(existing?.id ?? null);
      this.slugTouched = !!post.slug;
      this.form.set({
        title: post.title,
        slug: post.slug || headingId(post.title),
        excerpt: post.excerpt,
        content: post.content,
        coverUrl: post.coverUrl,
        category: BLOG_CATEGORIES.some(c => c.id === post.category) ? post.category : 'dicas',
        tags: post.tags.join(', '),
        authorName: post.authorName || EMPTY_FORM.authorName,
        status,
        publishedAt: toLocalInput(post.publishedAt || null),
        readingMinutes: post.readingMinutes,
        seoTitle: post.seoTitle,
        seoDescription: post.seoDescription,
      });
      this.openEditor();
      this.notify.success(existing
        ? `“${post.title}” carregado — já existe, salvar vai ATUALIZAR o artigo.`
        : `“${post.title}” carregado — confira e clique em Salvar.`);
    });
  }

  protected onCoverSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      this.notify.error('A capa deve ter no máximo 5 MB.');
      return;
    }
    this.uploading.set(true);
    this.api.uploadCover(file).subscribe({
      next: res => {
        this.uploading.set(false);
        this.updateForm('coverUrl', res.url);
        this.notify.success('Capa enviada.');
      },
      error: err => {
        this.uploading.set(false);
        this.notify.error(err?.error?.message ?? 'Não foi possível enviar a capa.');
      },
    });
  }

  protected save(): void {
    if (!this.canSave()) return;
    const payload = this.buildPayload(this.form());
    const editing = this.editingId();
    this.saving.set(true);

    const done = (saved: AdminBlogPost) => {
      this.posts.update(list => editing
        ? list.map(p => (p.id === saved.id ? saved : p))
        : [saved, ...list]);
      this.saving.set(false);
      this.notify.success(`Artigo “${saved.title}” salvo (${STATUS_LABEL[saved.effectiveStatus].toLowerCase()}).`);
      this.closeEditor();
    };
    const fail = (err: { status?: number; error?: { message?: string } }) => {
      this.saving.set(false);
      this.notify.error(err?.status === 409
        ? 'Já existe um artigo com esse slug.'
        : err?.error?.message ?? 'Não foi possível salvar o artigo.');
    };

    if (editing) this.api.update(editing, payload).subscribe({ next: done, error: fail });
    else this.api.create(payload).subscribe({ next: done, error: fail });
  }

  protected togglePublished(p: AdminBlogPost): void {
    const live = p.effectiveStatus !== 'DRAFT';
    const call = live ? this.api.unpublish(p.id) : this.api.publish(p.id);
    call.subscribe({
      next: saved => {
        this.posts.update(list => list.map(x => (x.id === saved.id ? saved : x)));
        this.notify.success(live ? 'Artigo despublicado.' : 'Artigo publicado.');
      },
      error: () => this.notify.error('Não foi possível alterar o status do artigo.'),
    });
  }

  protected remove(p: AdminBlogPost): void {
    if (!confirm(`Excluir o artigo "${p.title}"? Esta ação não pode ser desfeita.`)) return;
    this.api.remove(p.id).subscribe({
      next: () => {
        this.posts.update(list => list.filter(x => x.id !== p.id));
        if (this.editingId() === p.id) this.closeEditor();
        this.notify.success('Artigo excluído.');
      },
      error: () => this.notify.error('Não foi possível excluir o artigo.'),
    });
  }

  /** Link público (só faz sentido para o artigo no ar). */
  protected publicUrl(p: AdminBlogPost): string {
    return `/blog/${p.slug}`;
  }

  private buildPayload(f: PostForm): AdminBlogPayload {
    const date = f.publishedAt ? new Date(f.publishedAt) : null;
    return {
      title: f.title.trim(),
      slug: f.slug.trim() || null,
      excerpt: f.excerpt.trim() || null,
      content: f.content,
      coverUrl: f.coverUrl.trim() || null,
      category: f.category,
      tags: f.tags.split(',').map(t => t.trim()).filter(Boolean),
      authorName: f.authorName.trim() || null,
      status: f.status,
      publishedAt: date && !isNaN(date.getTime()) ? date.toISOString() : null,
      readingMinutes: f.readingMinutes && f.readingMinutes >= 1 ? f.readingMinutes : null,
      seoTitle: f.seoTitle.trim() || null,
      seoDescription: f.seoDescription.trim() || null,
    };
  }

  /** Fórmulas da pré-visualização no MathJax (com debounce enquanto digita). */
  private scheduleTypeset(): void {
    clearTimeout(this.typesetTimer);
    this.typesetTimer = setTimeout(() => {
      const el = this.previewRef?.nativeElement;
      if (el?.querySelector('.bp-math')) {
        (window as unknown as { MathJax?: { typesetPromise?: (els?: HTMLElement[]) => void } })
          .MathJax?.typesetPromise?.([el]);
      }
    }, 400);
  }
}
