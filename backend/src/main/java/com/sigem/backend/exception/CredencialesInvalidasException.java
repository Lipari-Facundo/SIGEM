package com.sigem.backend.exception;

/** Login fallido. Mismo mensaje para usuario inexistente, desactivado o contraseña incorrecta (→ 401). */
public class CredencialesInvalidasException extends RuntimeException {
    public CredencialesInvalidasException() {
        super("Usuario o contraseña incorrectos");
    }
}
