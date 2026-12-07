package com.platform.shared.security;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.mock.web.MockHttpServletRequest;

import java.lang.reflect.Method;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EncryptedResponseBodyAdviceTest {

    private final PayloadEncryptionService payloadEncryptionService =
        new PayloadEncryptionService(new com.fasterxml.jackson.databind.ObjectMapper(), "test-key");
    private final EncryptedResponseBodyAdvice advice = new EncryptedResponseBodyAdvice(payloadEncryptionService);

    @EncryptedResponse
    private void annotatedEndpoint() {
    }

    private void plainEndpoint() {
    }

    @Test
    void supports_trueOnlyForMethodsAnnotatedWithEncryptedResponse() throws NoSuchMethodException {
        assertThat(advice.supports(methodParameter("annotatedEndpoint"), MappingJackson2HttpMessageConverter.class))
            .isTrue();
        assertThat(advice.supports(methodParameter("plainEndpoint"), MappingJackson2HttpMessageConverter.class))
            .isFalse();
    }

    @Test
    void beforeBodyWrite_encryptsTheBodyWhenClientDeclaresSupportViaHeader() throws NoSuchMethodException {
        Object result = advice.beforeBodyWrite(
            Map.of("statement", "enunciado real"), methodParameter("annotatedEndpoint"),
            null, null, requestWithSupportHeader(), null
        );

        assertThat(result).isInstanceOf(EncryptedPayload.class);
        EncryptedPayload envelope = (EncryptedPayload) result;
        assertThat(envelope.data()).doesNotContain("enunciado real");
    }

    @Test
    void beforeBodyWrite_leavesBodyPlainWhenClientDoesNotDeclareSupport() throws NoSuchMethodException {
        // Caso do app mobile (Flutter) e de qualquer outro cliente que não implemente a
        // decriptação: sem o header, a mesma rota anotada continua devolvendo o DTO normal.
        Map<String, String> body = Map.of("statement", "enunciado real");

        Object result = advice.beforeBodyWrite(
            body, methodParameter("annotatedEndpoint"), null, null, requestWithoutSupportHeader(), null
        );

        assertThat(result).isSameAs(body);
    }

    private static ServerHttpRequest requestWithSupportHeader() {
        MockHttpServletRequest mock = new MockHttpServletRequest();
        mock.addHeader(EncryptedResponseBodyAdvice.SUPPORT_HEADER, EncryptedResponseBodyAdvice.SUPPORT_VALUE);
        return new ServletServerHttpRequest(mock);
    }

    private static ServerHttpRequest requestWithoutSupportHeader() {
        return new ServletServerHttpRequest(new MockHttpServletRequest());
    }

    @Test
    void beforeBodyWrite_passesThroughNullWithoutEncrypting() throws NoSuchMethodException {
        Object result = advice.beforeBodyWrite(null, methodParameter("annotatedEndpoint"), null, null, null, null);

        assertThat(result).isNull();
    }

    @Test
    void beforeBodyWrite_doesNotDoubleEncryptAnAlreadyEncryptedPayload() throws NoSuchMethodException {
        EncryptedPayload already = new EncryptedPayload("iv", "data");

        Object result = advice.beforeBodyWrite(already, methodParameter("annotatedEndpoint"), null, null, null, null);

        assertThat(result).isSameAs(already);
    }

    private MethodParameter methodParameter(String methodName) throws NoSuchMethodException {
        Method method = EncryptedResponseBodyAdviceTest.class.getDeclaredMethod(methodName);
        return new MethodParameter(method, -1);
    }
}
