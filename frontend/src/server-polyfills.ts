/**
 * ⚠️ TEMPORÁRIO — SSG/prerender para aprovação do AdSense (ver docs/SSG_ADSENSE.md).
 * Reversão pós-aprovação: apagar este arquivo (e os demais arquivos *.server.* / outputMode).
 *
 * Shim de `localStorage`/`sessionStorage` no ambiente de prerender (Node). O Angular SSR
 * fornece `document` (via DOM do servidor), mas NÃO fornece Web Storage. Vários serviços do
 * app leem `localStorage` já na instanciação (ThemeService, AuthService, ConsentService…),
 * então, sem este shim, o prerender quebraria com "localStorage is not defined".
 *
 * É um armazenamento em memória, efêmero por render (no servidor sempre "deslogado"/vazio —
 * exatamente o que queremos nas páginas públicas renderizadas para o crawler). NÃO define
 * `window` de propósito: o Angular detecta plataforma por `typeof window`, e forjá-lo
 * confundiria o SSR. Os poucos acessos a `window` no caminho público são guardados por
 * `isPlatformBrowser` nos componentes/serviços.
 */
function createMemoryStorage(): Storage {
  const map = new Map<string, string>();
  return {
    get length() {
      return map.size;
    },
    clear() {
      map.clear();
    },
    getItem(key: string): string | null {
      return map.has(key) ? map.get(key)! : null;
    },
    key(index: number): string | null {
      return Array.from(map.keys())[index] ?? null;
    },
    removeItem(key: string): void {
      map.delete(key);
    },
    setItem(key: string, value: string): void {
      map.set(key, String(value));
    },
  };
}

const globalRef = globalThis as unknown as {
  localStorage?: Storage;
  sessionStorage?: Storage;
};

if (typeof globalRef.localStorage === 'undefined') {
  globalRef.localStorage = createMemoryStorage();
}
if (typeof globalRef.sessionStorage === 'undefined') {
  globalRef.sessionStorage = createMemoryStorage();
}
