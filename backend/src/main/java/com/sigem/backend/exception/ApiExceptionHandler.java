package com.sigem.backend.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;
import java.util.Objects;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);
    static final String ERROR_INTERNO = "Ocurrió un error interno. Intentá nuevamente o avisá al administrador.";

    private static ResponseEntity<Map<String, String>> respuesta(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("message", message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("Hay datos inválidos en el formulario");
        return respuesta(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleNotReadable(HttpMessageNotReadableException ex) {
        return respuesta(HttpStatus.BAD_REQUEST,
                "Los datos enviados tienen un formato inválido (revisá fechas, números y opciones)");
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class})
    public ResponseEntity<Map<String, String>> handleBadParameter(Exception ex) {
        return respuesta(HttpStatus.BAD_REQUEST, "Parámetro inválido o faltante en la solicitud");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, String>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        return respuesta(HttpStatus.METHOD_NOT_ALLOWED, "Operación no permitida sobre este recurso");
    }

    @ExceptionHandler(ServicioNoDisponibleException.class)
    public ResponseEntity<Map<String, String>> handleNoDisponible(ServicioNoDisponibleException ex) {
        return respuesta(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage());
    }

    @ExceptionHandler({ResourceNotFoundException.class})
    public ResponseEntity<Map<String, String>> handleNotFound(ResourceNotFoundException ex) {
        return respuesta(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> handleNoResource(NoResourceFoundException ex) {
        return respuesta(HttpStatus.NOT_FOUND, "Recurso no encontrado");
    }

    @ExceptionHandler({ResourceConflictException.class, DataIntegrityViolationException.class})
    public ResponseEntity<Map<String, String>> handleConflict(RuntimeException ex) {
        String message = ex instanceof DataIntegrityViolationException
                ? "La operación entra en conflicto con el estado o las restricciones actuales"
                : ex.getMessage();
        return respuesta(HttpStatus.CONFLICT, message);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, String>> handleCambioSimultaneo(OptimisticLockingFailureException ex) {
        return respuesta(HttpStatus.CONFLICT,
                "El registro cambió mientras lo actualizabas (por ejemplo, terminó el turno). Recargá la pantalla y volvé a intentar");
    }

    @ExceptionHandler(CredencialesInvalidasException.class)
    public ResponseEntity<Map<String, String>> handleCredenciales(CredencialesInvalidasException ex) {
        return respuesta(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    @ExceptionHandler(CuentaInactivaException.class)
    public ResponseEntity<Map<String, String>> handleCuentaInactiva(CuentaInactivaException ex) {
        return respuesta(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(CuentaBloqueadaException.class)
    public ResponseEntity<Map<String, String>> handleBloqueo(CuentaBloqueadaException ex) {
        return respuesta(HttpStatus.LOCKED, ex.getMessage());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, String>> handleAuthentication(AuthenticationException ex) {
        return respuesta(HttpStatus.UNAUTHORIZED, "Sesión inválida o vencida. Iniciá sesión nuevamente.");
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(AccessDeniedException ex) {
        return respuesta(HttpStatus.FORBIDDEN, "No tenés permisos para realizar esta acción");
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<Map<String, String>> handleIllegalArgument(RuntimeException ex) {
        return respuesta(HttpStatus.BAD_REQUEST,
                ex.getMessage() != null ? ex.getMessage() : "Solicitud inválida");
    }

    /**
     * Las reglas de negocio heredadas lanzan RuntimeException con un mensaje para el usuario (→ 400).
     * Cualquier otra excepción inesperada (NPE, errores de JPA, etc.) es un 500 sin detalles internos.
     */
    /**
     * Canal de tiempo real: la conexión venció o el navegador se fue. La respuesta (text/event-stream)
     * ya está enviada, así que no se escribe nada ni se registra como error.
     */
    @ExceptionHandler({org.springframework.web.context.request.async.AsyncRequestTimeoutException.class,
            org.springframework.web.context.request.async.AsyncRequestNotUsableException.class})
    public void conexionDeTiempoRealCerrada() {
        // Nada que responder
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleRuntime(RuntimeException ex) {
        if (ex.getClass() == RuntimeException.class && ex.getMessage() != null) {
            return respuesta(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
        log.error("Error no controlado", ex);
        return respuesta(HttpStatus.INTERNAL_SERVER_ERROR, ERROR_INTERNO);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleUnexpected(Exception ex) {
        log.error("Error no controlado", ex);
        return respuesta(HttpStatus.INTERNAL_SERVER_ERROR, ERROR_INTERNO);
    }
}
