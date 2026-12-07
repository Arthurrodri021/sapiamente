package com.platform.shared.security;

import lombok.RequiredArgsConstructor;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Cifra (AES-GCM) o corpo das respostas de qualquer método de controller anotado com
 * {@link EncryptedResponse}, trocando o DTO normal por um {@link EncryptedPayload} antes da
 * serialização JSON final. Ver {@link PayloadEncryptionService} para o porquê/limites.
 *
 * Só cifra quando o cliente declara saber decifrar, via o header {@value #SUPPORT_HEADER}
 * (enviado pelo interceptor do frontend web). Sem o header, a resposta sai em texto plano —
 * isso é o que mantém o app mobile (Flutter, que consome os MESMOS endpoints de Trilha/
 * Simulado/Desafios e não implementa esta decriptação), o Swagger "Try it out" e qualquer
 * outro cliente (Postman, scripts) funcionando sem quebrar.
 */
@ControllerAdvice
@RequiredArgsConstructor
public class EncryptedResponseBodyAdvice implements ResponseBodyAdvice<Object> {

    public static final String SUPPORT_HEADER = "X-Accepts-Encrypted-Payload";
    public static final String SUPPORT_VALUE = "aes-gcm";

    private final PayloadEncryptionService payloadEncryptionService;

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return returnType.hasMethodAnnotation(EncryptedResponse.class);
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                   Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                   ServerHttpRequest request, ServerHttpResponse response) {
        if (body == null || body instanceof EncryptedPayload) {
            return body;
        }
        if (!SUPPORT_VALUE.equalsIgnoreCase(request.getHeaders().getFirst(SUPPORT_HEADER))) {
            return body;
        }
        return payloadEncryptionService.encrypt(body);
    }
}
