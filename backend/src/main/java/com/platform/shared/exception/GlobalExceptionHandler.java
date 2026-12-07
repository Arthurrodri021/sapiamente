package com.platform.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @Value("${spring.profiles.active:prod}")
    private String activeProfiles;

    private boolean isDev() {
        return activeProfiles != null && activeProfiles.contains("dev");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(
        MethodArgumentNotValidException ex, HttpServletRequest request
    ) {
        List<ErrorResponse.FieldError> fieldErrors = ex.getBindingResult().getFieldErrors()
            .stream()
            .map(fe -> new ErrorResponse.FieldError(fe.getField(), fe.getDefaultMessage()))
            .toList();

        return ResponseEntity.unprocessableEntity().body(
            ErrorResponse.withFieldErrors(
                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                "Validation Failed",
                "Dados inválidos",
                request.getRequestURI(),
                fieldErrors
            )
        );
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ErrorResponse> handleBusiness(BusinessException ex, HttpServletRequest request) {
        return ResponseEntity.status(ex.getStatus()).body(
            ErrorResponse.of(ex.getStatus().value(), ex.getStatus().getReasonPhrase(), ex.getMessage(), request.getRequestURI())
        );
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
            ErrorResponse.of(HttpStatus.UNAUTHORIZED.value(), "Unauthorized", "Credenciais inválidas", request.getRequestURI())
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
            ErrorResponse.of(HttpStatus.FORBIDDEN.value(), "Forbidden", "Acesso negado", request.getRequestURI())
        );
    }

    /**
     * Método HTTP não suportado (ex.: abrir no navegador — GET — um endpoint POST-only como o webhook).
     * Sem este handler, cairia no catch-all e viraria 500 com log de erro; o correto é 405, silencioso.
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotSupported(
        HttpRequestMethodNotSupportedException ex, HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(
            ErrorResponse.of(HttpStatus.METHOD_NOT_ALLOWED.value(), "Method Not Allowed",
                "Método não suportado neste endpoint", request.getRequestURI())
        );
    }

    /**
     * {@link ResponseStatusException} carrega o status pretendido (ex.: 400 do Turnstile, 404 de
     * recurso). Sem este handler, caía no catch-all e virava 500 com log de erro.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErrorResponse> handleResponseStatus(ResponseStatusException ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.resolve(ex.getStatusCode().value());
        String error = status != null ? status.getReasonPhrase() : "Error";
        String msg = ex.getReason() != null ? ex.getReason() : error;
        return ResponseEntity.status(ex.getStatusCode()).body(
            ErrorResponse.of(ex.getStatusCode().value(), error, msg, request.getRequestURI())
        );
    }

    // ── Erros do CLIENTE ──────────────────────────────────────────────────────────────────────
    // Sem estes handlers, tudo abaixo caía no catch-all e virava 500 + stack trace + evento no
    // Sentry, inflando a taxa de 5xx (rota inexistente de app antigo, scanner, JSON malformado...).
    // Log em DEBUG/WARN, sem stack trace; a mensagem devolvida é genérica (não ecoa o input).

    /** Rota/recurso inexistente (ex.: app antigo chamando endpoint renomeado). */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> handleNoResource(Exception ex, HttpServletRequest request) {
        log.debug("event=route_not_found path={}", request.getRequestURI());
        return clientError(HttpStatus.NOT_FOUND, "Recurso não encontrado", request);
    }

    /** Corpo ausente, JSON malformado ou com tipo errado num campo. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest request) {
        log.debug("event=bad_request_body path={}", request.getRequestURI());
        return clientError(HttpStatus.BAD_REQUEST, "Corpo da requisição inválido", request);
    }

    /** Parâmetro/path com tipo errado (ex.: UUID inválido em /api/attempts/{id}). */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        log.debug("event=bad_request_param path={} param={}", request.getRequestURI(), ex.getName());
        return clientError(HttpStatus.BAD_REQUEST, "Parâmetro inválido: " + ex.getName(), request);
    }

    @ExceptionHandler({
        MissingServletRequestParameterException.class,
        MissingServletRequestPartException.class,
        MissingRequestHeaderException.class
    })
    public ResponseEntity<ErrorResponse> handleMissingInput(Exception ex, HttpServletRequest request) {
        log.debug("event=bad_request_missing path={}", request.getRequestURI());
        return clientError(HttpStatus.BAD_REQUEST, "Parâmetro obrigatório ausente", request);
    }

    @ExceptionHandler({ConstraintViolationException.class, HandlerMethodValidationException.class})
    public ResponseEntity<ErrorResponse> handleConstraintViolation(Exception ex, HttpServletRequest request) {
        log.debug("event=bad_request_validation path={}", request.getRequestURI());
        return clientError(HttpStatus.BAD_REQUEST, "Dados inválidos", request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleMaxUpload(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        log.warn("event=upload_too_large path={}", request.getRequestURI());
        return clientError(HttpStatus.PAYLOAD_TOO_LARGE, "Arquivo excede o tamanho máximo permitido", request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMediaType(HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        log.debug("event=unsupported_media_type path={}", request.getRequestURI());
        return clientError(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Tipo de conteúdo não suportado", request);
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ErrorResponse> handleNotAcceptable(HttpMediaTypeNotAcceptableException ex, HttpServletRequest request) {
        return clientError(HttpStatus.NOT_ACCEPTABLE, "Formato de resposta não suportado", request);
    }

    /**
     * Violação de unicidade/FK que escapou da validação do serviço (ex.: duas requisições
     * concorrentes criando o mesmo registro). Conflito, não erro interno. WARN (sem stack trace)
     * porque pode indicar uma checagem faltando no serviço.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("event=data_integrity_violation path={} cause={}", request.getRequestURI(),
            ex.getMostSpecificCause().getClass().getSimpleName());
        return clientError(HttpStatus.CONFLICT, "Conflito com o estado atual do recurso", request);
    }

    /**
     * Escrita concorrente na mesma linha versionada (@Version em user_progress/coupons — ex.: duas
     * compras simultâneas com saldo para uma). A transação perdedora é desfeita inteira; o cliente
     * pode repetir. 409 + WARN (sem stack trace): rajadas disso indicam tentativa de double-spend.
     */
    @ExceptionHandler({OptimisticLockingFailureException.class, jakarta.persistence.OptimisticLockException.class})
    public ResponseEntity<ErrorResponse> handleOptimisticLock(Exception ex, HttpServletRequest request) {
        log.warn("event=concurrent_update_rejected path={}", request.getRequestURI());
        return clientError(HttpStatus.CONFLICT,
            "Outra operação foi feita ao mesmo tempo. Atualize e tente novamente.", request);
    }

    private ResponseEntity<ErrorResponse> clientError(HttpStatus status, String message, HttpServletRequest request) {
        return ResponseEntity.status(status).body(
            ErrorResponse.of(status.value(), status.getReasonPhrase(), message, request.getRequestURI())
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneral(Exception ex, HttpServletRequest request) {
        log.error("event=unhandled_exception path={} message={}", request.getRequestURI(), ex.getMessage(), ex);
        // Em produção não vaza classe/mensagem da exceção; detalhe fica só no log do servidor.
        String msg = isDev()
            ? ex.getClass().getSimpleName() + ": " + ex.getMessage()
            : "Erro interno do servidor";
        return ResponseEntity.internalServerError().body(
            ErrorResponse.of(500, "Internal Server Error", msg, request.getRequestURI())
        );
    }
}
