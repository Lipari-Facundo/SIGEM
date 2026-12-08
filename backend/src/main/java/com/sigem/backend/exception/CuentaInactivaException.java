package com.sigem.backend.exception;

/**
 * Login con la contraseña correcta de un usuario dado de baja (→ 403). Solo se informa cuando
 * la contraseña es correcta, para no revelar qué usuarios existen.
 */
public class CuentaInactivaException extends RuntimeException {
    public CuentaInactivaException() {
        super("Tu usuario está inactivo. Comunicate con el administrador del sistema para volver a habilitarlo.");
    }
}
