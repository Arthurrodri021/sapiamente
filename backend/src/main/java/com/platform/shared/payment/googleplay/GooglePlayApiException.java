package com.platform.shared.payment.googleplay;

/** Falha ao falar com a Google Play Developer API (rede, autenticação ou erro 5xx/4xx). */
public class GooglePlayApiException extends RuntimeException {

    private final int status;

    public GooglePlayApiException(String message, Throwable cause) {
        super(message, cause);
        this.status = 0;
    }

    public GooglePlayApiException(String message, int status) {
        super(message);
        this.status = status;
    }

    /** Status HTTP devolvido pela API (0 quando não houve resposta). */
    public int status() {
        return status;
    }

    /** 404/410: o token não existe para este pacote (compra falsa ou de outro app). */
    public boolean isInvalidToken() {
        return status == 404 || status == 410 || status == 400;
    }
}
