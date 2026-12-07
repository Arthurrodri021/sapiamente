package com.platform.shared.exception;

import org.springframework.http.HttpStatus;

public class BusinessException extends RuntimeException {

    private final HttpStatus status;

    public BusinessException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public static BusinessException notFound(String resource) {
        return new BusinessException(resource + " não encontrado", HttpStatus.NOT_FOUND);
    }

    public static BusinessException conflict(String message) {
        return new BusinessException(message, HttpStatus.CONFLICT);
    }

    public static BusinessException unauthorized(String message) {
        return new BusinessException(message, HttpStatus.UNAUTHORIZED);
    }

    public static BusinessException forbidden() {
        return new BusinessException("Acesso negado", HttpStatus.FORBIDDEN);
    }

    public static BusinessException forbidden(String message) {
        return new BusinessException(message, HttpStatus.FORBIDDEN);
    }

    public static BusinessException badRequest(String message) {
        return new BusinessException(message, HttpStatus.BAD_REQUEST);
    }

    /** Saldo de moedas insuficiente / pagamento necessário (HTTP 402). */
    public static BusinessException paymentRequired(String message) {
        return new BusinessException(message, HttpStatus.PAYMENT_REQUIRED);
    }

    public HttpStatus getStatus() {
        return status;
    }
}
