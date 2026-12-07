/**
 * Lê um artigo em Markdown com front matter (o formato de docs/blog/posts/*.md, o mesmo usado
 * por scripts/blog/importar-posts.mjs): bloco entre linhas "---" com `chave: valor`, depois o
 * corpo. Usado pelo botão "Importar .md" do editor do admin.
 */
export interface BlogFrontMatterPost {
  title: string;
  slug: string;
  category: string;
  excerpt: string;
  tags: string[];
  authorName: string;
  coverUrl: string;
  /** ISO 8601 ou ''. */
  publishedAt: string;
  status: string;
  readingMinutes: number | null;
  seoTitle: string;
  seoDescription: string;
  content: string;
}

export function parseBlogFrontMatter(raw: string): BlogFrontMatterPost {
  const text = raw.replace(/^﻿/, '').replace(/\r\n?/g, '\n');
  const m = /^---\n([\s\S]*?)\n---\n?([\s\S]*)$/.exec(text);
  if (!m) throw new Error('Arquivo sem front matter (bloco entre linhas "---" no topo).');

  const meta: Record<string, string> = {};
  for (const line of m[1].split('\n')) {
    const kv = /^(\w+):\s*(.*)$/.exec(line);
    if (kv) meta[kv[1]] = kv[2].trim().replace(/^"(.*)"$/, '$1').replace(/^'(.*)'$/, '$1');
  }
  if (!meta['title']) throw new Error('O front matter precisa ter "title".');

  const minutes = Number(meta['readingMinutes']);
  return {
    title: meta['title'],
    slug: meta['slug'] ?? '',
    category: meta['category'] ?? '',
    excerpt: meta['excerpt'] ?? '',
    tags: (meta['tags'] ?? '').split(',').map(t => t.trim()).filter(Boolean),
    authorName: meta['author'] ?? '',
    coverUrl: meta['cover'] ?? '',
    publishedAt: meta['publishedAt'] ?? '',
    status: (meta['status'] ?? 'PUBLISHED').toUpperCase(),
    readingMinutes: Number.isFinite(minutes) && minutes >= 1 ? minutes : null,
    seoTitle: meta['seoTitle'] ?? '',
    seoDescription: meta['seoDescription'] ?? '',
    content: m[2].trim() + '\n',
  };
}
