import { Pipe, PipeTransform, inject } from '@angular/core';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { ImageUrlService } from '../../core/services/image-url.service';

/** Escapa caracteres especiais de HTML para prevenir XSS em conteúdo derivado de dados. */
function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

export function parseFormatTags(raw: string, imageResolver?: (code: string) => string): string {
  if (!raw) return '';

  const maths: string[] = [];
  const imgs: string[] = [];
  let html = raw;

  // 1. Extrai blocos math antes do escape — |math|...|/math|
  html = html.replace(/\|math\|([\s\S]*?)\|\/math\|/g, (_, f) => {
    maths.push(f);
    return `\x00MATH${maths.length - 1}\x00`;
  });

  // 2. Extrai imagens antes do escape — |img|...|/img|
  html = html.replace(/\|img\|([\s\S]*?)\|\/img\|/g, (_, u) => {
    imgs.push(u.trim());
    return `\x00IMG${imgs.length - 1}\x00`;
  });

  // 3. Escapa HTML do texto plano (XSS)
  html = html
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');

  // 4. Parágrafo |t:t| — no conteúdo real NÃO existe |/t:t| de fechamento; a convenção é
  //    |t:t|Texto do parágrafo.|t:l|. O parágrafo vai do |t:t| até o próximo bloco
  //    (|t:t|, |t:titulo|, |t:legenda|, |t:c| ou imagem) ou o fim, absorvendo o(s) |t:l|
  //    que o separam do próximo bloco. |t:l| internos (listas) continuam virando <br> depois.
  html = html.replace(
    /\|t:t\|([\s\S]*?)(?=\|t:t\||\|t:titulo\||\|t:legenda\||\|t:c\||\x00IMG|$)/g,
    (_, content) => `<p class="fmt-p">${content.replace(/(?:\|t:l\|\s*)+$/, '')}</p>`
  );

  // 4b. Tags de bloco com abertura+fechamento
  html = html.replace(/\|t:titulo\|([\s\S]*?)\|\/t:titulo\|/g,  '<div class="fmt-titulo">$1</div>');
  html = html.replace(/\|t:legenda\|([\s\S]*?)\|\/t:legenda\|/g, '<div class="fmt-legenda">$1</div>');
  html = html.replace(/\|t:c\|([\s\S]*?)\|\/t:c\|/g,            '<div class="fmt-center">$1</div>');

  // 5. Tags inline com abertura+fechamento
  html = html.replace(/\|t:grande\|([\s\S]*?)\|\/t:grande\|/g,   '<span class="fmt-grande">$1</span>');
  html = html.replace(/\|t:pequeno\|([\s\S]*?)\|\/t:pequeno\|/g, '<span class="fmt-pequeno">$1</span>');
  html = html.replace(/\|t:n\|([\s\S]*?)\|\/t:n\|/g,             '<strong>$1</strong>');
  html = html.replace(/\|t:i\|([\s\S]*?)\|\/t:i\|/g,             '<em>$1</em>');
  html = html.replace(/\|t:s\|([\s\S]*?)\|\/t:s\|/g,             '<u>$1</u>');

  // 6. Tags auto-fechadas
  html = html.replace(/\|t:l\|/g,   '<br>');
  html = html.replace(/\|t:tab\|/g, '<span class="fmt-tab"></span>');

  // 7. Descarta tags órfãs restantes
  html = html.replace(/\|\/t:[a-z:]+\|/g, '');
  html = html.replace(/\|t:[a-z:]+\|/g,   '');

  // 8. Restaura imagens — resolve code → URL via imageResolver, ou usa o valor literal.
  //    code e url derivam de dados → precisam ser escapados antes de virar HTML (XSS).
  html = html.replace(/\x00IMG(\d+)\x00/g, (_, i) => {
    const code = imgs[+i];
    const url  = imageResolver ? imageResolver(code) : code;
    if (!url) {
      const safeCode = escapeHtml(code);
      return `<span class="fmt-img-missing" title="${safeCode}">[imagem: ${safeCode}]</span>`;
    }
    const safeUrl = escapeHtml(url);
    return `<img class="fmt-img" src="${safeUrl}" alt="Imagem da questão" loading="lazy">`;
  });

  // 9. Restaura fórmulas (delimitador inline do MathJax). O conteúdo é escapado: o browser
  //    decodifica as entidades no nó de texto, então o MathJax ainda recebe os caracteres reais.
  html = html.replace(/\x00MATH(\d+)\x00/g, (_, i) => `\\(${escapeHtml(maths[+i])}\\)`);

  // 10. Quebras de linha restantes → <br>
  html = html.replace(/\n/g, '<br>');

  // 11. Colapsa <br> adjacentes a elementos de bloco (imagem, legenda, título, centralizado,
  //     parágrafo). O bloco já quebra a linha por si só; o <br> extra vindo de um |t:l| entre
  //     a imagem e a legenda (ou entre blocos) gerava salto de linha indevido — um espaço em
  //     branco grande. Remover o <br> encostado no bloco aproxima a legenda da imagem, como no
  //     original. Blocos continuam empilhados verticalmente normalmente.
  const BLOCK_OPEN  = '<img\\b[^>]*>|<div class="fmt-(?:legenda|titulo|center)">|<p class="fmt-p">';
  const BLOCK_CLOSE = '<img\\b[^>]*>|</div>|</p>';
  html = html.replace(new RegExp(`(?:<br>\\s*)+(?=${BLOCK_OPEN})`, 'g'), '');
  html = html.replace(new RegExp(`(${BLOCK_CLOSE})(?:\\s*<br>)+`, 'g'), '$1');

  return html;
}

@Pipe({ name: 'formatText', standalone: true, pure: true })
export class FormatTextPipe implements PipeTransform {
  private sanitizer = inject(DomSanitizer);
  private images    = inject(ImageUrlService);

  /**
   * `cacheBust` (opcional) vira `?v=<token>` nas URLs de imagem — usado nas telas de admin para
   * ver a imagem sobrescrita imediatamente, sem esperar o cache da CDN expirar. Nas telas do aluno
   * o arg é omitido e as imagens são cacheadas normalmente.
   */
  transform(value: string | null | undefined, cacheBust?: string | number | null): SafeHtml {
    const resolver = (code: string) => this.images.getUrl(code, cacheBust);
    return this.sanitizer.bypassSecurityTrustHtml(parseFormatTags(value ?? '', resolver));
  }
}
