import { parseBlogFrontMatter } from './blog-front-matter';

describe('parseBlogFrontMatter', () => {
  it('lê os campos do front matter e o corpo', () => {
    const post = parseBlogFrontMatter(
      '---\r\ntitle: "Guia: ENEM 2026"\r\nslug: guia-enem-2026\r\ncategory: enem\r\n'
      + 'tags: enem, redação\r\ncover: /assets/blog/x.svg\r\npublishedAt: 2026-10-27T12:00:00Z\r\n---\r\n'
      + '## Título\r\n\r\nTexto.\r\n');
    expect(post.title).toBe('Guia: ENEM 2026');
    expect(post.slug).toBe('guia-enem-2026');
    expect(post.tags).toEqual(['enem', 'redação']);
    expect(post.coverUrl).toBe('/assets/blog/x.svg');
    expect(post.status).toBe('PUBLISHED');
    expect(post.content).toBe('## Título\n\nTexto.\n');
  });

  it('rejeita arquivo sem front matter ou sem título', () => {
    expect(() => parseBlogFrontMatter('# só markdown')).toThrow();
    expect(() => parseBlogFrontMatter('---\nslug: x\n---\ncorpo')).toThrow();
  });
});
