package com.sigem.backend.exception;

/** Cuenta bloqueada temporalmente por intentos de login fallidos (→ 423). */
public class CuentaBloqueadaException extends RuntimeException {
    public CuentaBloqueadaException(long minutosRestantes) {
        super("Cuenta bloqueada por intentos fallidos. Probá de nuevo en " + minutosRestantes
                + (minutosRestantes == 1 ? " minuto." : " minutos."));
    }
}
