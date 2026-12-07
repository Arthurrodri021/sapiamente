import { Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';

/**
 * Resolve o código de uma imagem de questão (ex.: "CODE.jpg", extraído de |img|CODE.jpg|/img|)
 * para a URL pública na CDN do Cloudflare R2, por convenção: `${cdnBaseUrl}/questions/CODE.jpg`.
 *
 * Sem `cdnBaseUrl` configurado, devolve '' — o FormatTextPipe então mostra um placeholder
 * "[imagem: CODE]" em vez de um <img> quebrado.
 */
@Injectable({ providedIn: 'root' })
export class ImageUrlService {
  private readonly base = (environment.cdnBaseUrl ?? '').replace(/\/+$/, '');

  /**
   * Resolve o código para a URL pública na CDN. Um `version` opcional vira `?v=<version>` para
   * cache-busting: como a CDN indexa o cache pela URL completa (incluindo a query), mudar o token
   * força buscar os bytes atuais mesmo quando a imagem foi sobrescrita na mesma key (usado no
   * admin, para o revisor ver a imagem trocada na hora sem esperar a expiração do cache).
   */
  getUrl(code: string, version?: string | number | null): string {
    const name = (code ?? '').trim();
    if (!name || !this.base) return '';
    const url = `${this.base}/questions/${name}`;
    return version !== undefined && version !== null && `${version}` !== ''
      ? `${url}?v=${encodeURIComponent(String(version))}`
      : url;
  }
}
