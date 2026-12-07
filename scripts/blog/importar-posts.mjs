#!/usr/bin/env node
/**
 * Publica no blog os artigos versionados em docs/blog/posts/*.md, via API do admin.
 * Cria o artigo quando o slug ainda não existe e ATUALIZA quando já existe — pode rodar de novo
 * sem duplicar (edições feitas pelo admin no painel são sobrescritas pelo arquivo).
 *
 * Uso:
 *   BLOG_ADMIN_EMAIL=... BLOG_ADMIN_PASSWORD=... node scripts/blog/importar-posts.mjs
 *   BLOG_ADMIN_TOKEN=<jwt> node scripts/blog/importar-posts.mjs --api https://api.sapiamente.com/api
 *
 * Opções:
 *   --api <url>      Base da API (padrão: http://localhost:8080/api)
 *   --dir <pasta>    Pasta dos .md (padrão: docs/blog/posts)
 *   --only <slug>    Publica só esse slug
 *   --dry-run        Só valida e mostra o que faria, sem chamar a API
 *
 * Formato do arquivo: front matter entre linhas "---" (chave: valor) + corpo em Markdown.
 * Chaves: title, slug, category, excerpt, tags (separadas por vírgula), author, cover,
 * publishedAt (ISO), status (padrão PUBLISHED), seoTitle, seoDescription, readingMinutes.
 */
import { readFileSync, readdirSync } from 'node:fs';
import { join, resolve } from 'node:path';

function arg(name, fallback) {
  const i = process.argv.indexOf(`--${name}`);
  return i >= 0 && process.argv[i + 1] && !process.argv[i + 1].startsWith('--') ? process.argv[i + 1] : fallback;
}
const API = arg('api', 'http://localhost:8080/api').replace(/\/+$/, '');
const DIR = resolve(arg('dir', 'docs/blog/posts'));
const ONLY = arg('only', '');
const DRY = process.argv.includes('--dry-run');

function parsePost(file) {
  const raw = readFileSync(file, 'utf8').replace(/\r\n?/g, '\n');
  const m = /^---\n([\s\S]*?)\n---\n([\s\S]*)$/.exec(raw);
  if (!m) throw new Error(`${file}: front matter ausente (bloco entre "---")`);
  const meta = {};
  for (const line of m[1].split('\n')) {
    const kv = /^(\w+):\s*(.*)$/.exec(line);
    if (!kv) continue;
    meta[kv[1]] = kv[2].trim().replace(/^"(.*)"$/, '$1').replace(/^'(.*)'$/, '$1');
  }
  for (const key of ['title', 'slug', 'category']) {
    if (!meta[key]) throw new Error(`${file}: campo obrigatório "${key}" ausente`);
  }
  return {
    title: meta.title,
    slug: meta.slug,
    excerpt: meta.excerpt || null,
    content: m[2].trim() + '\n',
    coverUrl: meta.cover || null,
    category: meta.category,
    tags: (meta.tags || '').split(',').map(t => t.trim()).filter(Boolean),
    authorName: meta.author || null,
    status: (meta.status || 'PUBLISHED').toUpperCase(),
    publishedAt: meta.publishedAt || null,
    readingMinutes: meta.readingMinutes ? Number(meta.readingMinutes) : null,
    seoTitle: meta.seoTitle || null,
    seoDescription: meta.seoDescription || null,
  };
}

async function api(path, { method = 'GET', token, body } = {}) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${path} → HTTP ${res.status}: ${text.slice(0, 300)}`);
  return text ? JSON.parse(text) : null;
}

async function getToken() {
  if (process.env.BLOG_ADMIN_TOKEN) return process.env.BLOG_ADMIN_TOKEN;
  const email = process.env.BLOG_ADMIN_EMAIL;
  const password = process.env.BLOG_ADMIN_PASSWORD;
  if (!email || !password) {
    throw new Error('Defina BLOG_ADMIN_TOKEN, ou BLOG_ADMIN_EMAIL + BLOG_ADMIN_PASSWORD (conta ADMIN).');
  }
  const res = await api('/auth/login', { method: 'POST', body: { email, password } });
  return res.accessToken;
}

const files = readdirSync(DIR).filter(f => f.endsWith('.md')).sort().map(f => join(DIR, f));
const posts = files.map(parsePost).filter(p => !ONLY || p.slug === ONLY);
if (!posts.length) {
  console.error(`Nenhum artigo encontrado em ${DIR}${ONLY ? ` com slug "${ONLY}"` : ''}.`);
  process.exit(1);
}

console.log(`${posts.length} artigo(s) em ${DIR} → ${API}${DRY ? ' (dry-run)' : ''}`);
if (DRY) {
  posts.forEach(p => console.log(`  • ${p.slug} [${p.category}] ${p.status} ${p.publishedAt ?? '(agora)'} — ${p.content.length} caracteres`));
  process.exit(0);
}

try {
  const token = await getToken();
  const existing = await api('/admin/blog/posts', { token });
  const bySlug = new Map(existing.map(p => [p.slug, p]));
  for (const post of posts) {
    const current = bySlug.get(post.slug);
    const saved = current
      ? await api(`/admin/blog/posts/${current.id}`, { method: 'PUT', token, body: post })
      : await api('/admin/blog/posts', { method: 'POST', token, body: post });
    console.log(`  ${current ? 'atualizado' : 'criado    '} ${saved.slug} → ${saved.effectiveStatus} (${saved.readingMinutes} min)`);
  }
  console.log('Pronto.');
} catch (err) {
  console.error(`Falhou: ${err.message}`);
  process.exit(1);
}
