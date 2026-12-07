package com.platform.shared.security.turnstile;

import com.platform.config.TurnstileConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TurnstileServiceTest {

    @Mock
    TurnstileApi api;

    private TurnstileService service(String secret) {
        TurnstileConfig config = new TurnstileConfig();
        config.setSecret(secret);
        return new TurnstileService(config, api);
    }

    @Test
    void desativado_naoValida_mesmoSemToken() {
        TurnstileService service = service(""); // secret em branco => desativado
        assertDoesNotThrow(() -> service.verifyOrThrow(null));
        verifyNoInteractions(api);
    }

    @Test
    void ativo_tokenNulo_lanca400() {
        TurnstileService service = service("secret-x");
        ResponseStatusException ex =
            assertThrows(ResponseStatusException.class, () -> service.verifyOrThrow(null));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(api);
    }

    @Test
    void ativo_tokenEmBranco_lanca400() {
        TurnstileService service = service("secret-x");
        assertThrows(ResponseStatusException.class, () -> service.verifyOrThrow("   "));
        verifyNoInteractions(api);
    }

    @Test
    void ativo_tokenInvalido_lanca400() {
        TurnstileService service = service("secret-x");
        when(api.verify(eq("bad-token"), any())).thenReturn(false);
        assertThrows(ResponseStatusException.class, () -> service.verifyOrThrow("bad-token"));
    }

    @Test
    void ativo_tokenValido_passa() {
        TurnstileService service = service("secret-x");
        when(api.verify(eq("good-token"), any())).thenReturn(true);
        assertDoesNotThrow(() -> service.verifyOrThrow("good-token"));
        verify(api).verify(eq("good-token"), any());
    }

    @AfterEach
    void limpaContexto() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static void requisicao(String origin) {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
        if (origin != null) req.addHeader("Origin", origin);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    @Test
    void ativo_appSemOrigin_naoExigeToken() {
        requisicao(null); // app mobile (Dio) não envia Origin
        TurnstileService service = service("secret-x");
        assertDoesNotThrow(() -> service.verifyOrThrow(null));
        verifyNoInteractions(api);
    }

    @Test
    void ativo_navegadorComOrigin_semToken_lanca400() {
        requisicao("https://sapiamente.com");
        TurnstileService service = service("secret-x");
        assertThrows(ResponseStatusException.class, () -> service.verifyOrThrow(null));
    }

    @Test
    void ativo_navegadorComOrigin_tokenValido_passa() {
        requisicao("https://sapiamente.com");
        TurnstileService service = service("secret-x");
        when(api.verify(eq("good-token"), any())).thenReturn(true);
        assertDoesNotThrow(() -> service.verifyOrThrow("good-token"));
    }
}
