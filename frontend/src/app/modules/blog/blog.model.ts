import { environment } from '../../../environments/environment';

/** Card da listagem (sem o conteúdo). Espelha BlogDtos.BlogPostSummary do backend. */
export interface BlogPostSummary {
  slug: string;
  title: string;
  excerpt: string | null;
  coverUrl: string | null;
  category: BlogCategoryId;
  categoryLabel: string;
  tags: string[];
  authorName: string | null;
  publishedAt: string | null;
  readingMinutes: number;
}

/** Artigo completo. Espelha BlogDtos.BlogPostDetail. */
export interface BlogPostDetail extends BlogPostSummary {
  content: string;
  updatedAt: string | null;
  seoTitle: string | null;
  seoDescription: string | null;
}

export interface BlogPostPage {
  items: BlogPostSummary[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export type BlogCategoryId = 'dicas' | 'enem' | 'vestibulares' | 'concursos' | 'novidades' | 'plataforma';

/**
 * Catálogo de categorias. Espelha o enum BlogCategory do backend — manter os dois em sincronia.
 * `cover` = cor (token) da capa quando o post não tem imagem; `word` = palavra curta na capa.
 */
export const BLOG_CATEGORIES: ReadonlyArray<{ id: BlogCategoryId; label: string; cover: string; word: string }> = [
  { id: 'dicas',        label: 'Dicas de estudo', cover: 'var(--teal)',      word: 'Dicas' },
  { id: 'enem',         label: 'ENEM',            cover: 'var(--lime)',      word: 'ENEM' },
  { id: 'vestibulares', label: 'Vestibulares',    cover: 'var(--gold)',      word: 'Vestibular' },
  { id: 'concursos',    label: 'Concursos',       cover: 'var(--coral)',     word: 'Concursos' },
  { id: 'novidades',    label: 'Novidades',       cover: 'var(--teal-deep)', word: 'Novidades' },
  { id: 'plataforma',   label: 'Usando a Sapiamente', cover: 'var(--violet)', word: 'Sapiamente' },
];

export function blogCategory(id: string | null | undefined) {
  return BLOG_CATEGORIES.find(c => c.id === id) ?? null;
}

/** Capa enviada pelo admin pode vir como key relativa (R2 sem base pública) → prefixa a CDN. */
export function blogCoverSrc(url: string | null | undefined): string {
  const u = (url ?? '').trim();
  if (!u) return '';
  if (/^https?:\/\//i.test(u) || u.startsWith('/')) return u;
  const base = (environment.cdnBaseUrl ?? '').replace(/\/+$/, '');
  return base ? `${base}/${u}` : '';
}

const DATE_FMT = new Intl.DateTimeFormat('pt-BR', { day: 'numeric', month: 'short', year: 'numeric' });

/** "12 de out. de 2026". */
export function blogDate(iso: string | null | undefined): string {
  if (!iso) return '';
  const d = new Date(iso);
  return isNaN(d.getTime()) ? '' : DATE_FMT.format(d);
}

/** Iniciais do autor para o avatar ("Equipe Sapiamente" → "ES"). */
export function authorInitials(name: string | null | undefined): string {
  const parts = (name ?? 'Sapiamente').trim().split(/\s+/).filter(Boolean);
  return parts.slice(0, 2).map(p => p[0]!.toUpperCase()).join('') || 'S';
}
