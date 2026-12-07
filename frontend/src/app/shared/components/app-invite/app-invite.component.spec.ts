import { buildAppIntentUrl, isAndroidBrowser, PLAY_STORE_URL } from './app-invite.component';

describe('AppInvite helpers', () => {
  it('monta o intent do Chrome com o pacote do app e a Play Store como fallback', () => {
    const url = buildAppIntentUrl('abc_123');
    expect(url.startsWith('intent://open?code=abc_123#Intent;scheme=sapiamente;')).toBe(true);
    expect(url).toContain('package=com.sapiamente.sapiamente_app;');
    expect(url).toContain(`S.browser_fallback_url=${encodeURIComponent(PLAY_STORE_URL)};end`);
  });

  it('sem login abre o app sem código', () => {
    expect(buildAppIntentUrl(null).startsWith('intent://open#Intent;')).toBe(true);
  });

  it('só considera navegador Android (não iPhone, desktop nem WebView)', () => {
    expect(isAndroidBrowser('Mozilla/5.0 (Linux; Android 14; SM-A546E) AppleWebKit/537.36 Chrome/129.0 Mobile Safari/537.36')).toBe(true);
    expect(isAndroidBrowser('Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) Safari/604.1')).toBe(false);
    expect(isAndroidBrowser('Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/129.0 Safari/537.36')).toBe(false);
    expect(isAndroidBrowser('Mozilla/5.0 (Linux; Android 14; wv) AppleWebKit/537.36')).toBe(false);
  });
});
