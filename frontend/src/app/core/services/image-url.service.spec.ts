import { ImageUrlService } from './image-url.service';
import { environment } from '../../../environments/environment';

describe('ImageUrlService', () => {
  function withBase(base: string): ImageUrlService {
    (environment as { cdnBaseUrl?: string }).cdnBaseUrl = base;
    return new ImageUrlService();
  }

  afterEach(() => {
    (environment as { cdnBaseUrl?: string }).cdnBaseUrl = '';
  });

  it('resolve o código para a URL da CDN por convenção', () => {
    const svc = withBase('https://cdn.example.com');
    expect(svc.getUrl('CODE.jpg')).toBe('https://cdn.example.com/questions/CODE.jpg');
  });

  it('remove barras finais da base', () => {
    const svc = withBase('https://cdn.example.com///');
    expect(svc.getUrl('A.png')).toBe('https://cdn.example.com/questions/A.png');
  });

  it('faz trim do código', () => {
    const svc = withBase('https://cdn.example.com');
    expect(svc.getUrl('  B.webp  ')).toBe('https://cdn.example.com/questions/B.webp');
  });

  it('devolve string vazia quando a base não está configurada', () => {
    const svc = withBase('');
    expect(svc.getUrl('CODE.jpg')).toBe('');
  });

  it('devolve string vazia para código vazio', () => {
    const svc = withBase('https://cdn.example.com');
    expect(svc.getUrl('')).toBe('');
  });

  it('anexa ?v= quando um version é passado (cache-bust)', () => {
    const svc = withBase('https://cdn.example.com');
    expect(svc.getUrl('CODE.jpg', 1737000000000)).toBe(
      'https://cdn.example.com/questions/CODE.jpg?v=1737000000000',
    );
  });

  it('ignora version vazio/nulo (sem query)', () => {
    const svc = withBase('https://cdn.example.com');
    expect(svc.getUrl('CODE.jpg', '')).toBe('https://cdn.example.com/questions/CODE.jpg');
    expect(svc.getUrl('CODE.jpg', null)).toBe('https://cdn.example.com/questions/CODE.jpg');
  });
});
