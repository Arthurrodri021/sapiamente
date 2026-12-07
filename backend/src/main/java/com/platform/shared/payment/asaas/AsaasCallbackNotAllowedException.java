package com.platform.shared.payment.asaas;

/**
 * O Asaas rejeitou o callback de retorno automático porque a conta não tem
 * um site/domínio cadastrado (Minha Conta → Informações). O chamador deve
 * tentar novamente sem callback — o ciclo de vida segue garantido pelo webhook.
 */
public class AsaasCallbackNotAllowedException extends RuntimeException {
    public AsaasCallbackNotAllowedException() {
        super("Conta Asaas sem domínio cadastrado para callback");
    }
}
