package com.sigem.backend.exception;

/** Un servicio externo no está configurado o no respondió (se traduce a 503). */
public class ServicioNoDisponibleException extends RuntimeException {
    public ServicioNoDisponibleException(String message) {
        super(message);
    }
}
