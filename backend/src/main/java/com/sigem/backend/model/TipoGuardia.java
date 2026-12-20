package com.sigem.backend.model;

public enum TipoGuardia {
    MOVIL,
    CENTRAL,
    /** Guardia del Despachador en la central: con turno y sin móvil, como la de la Coordinación. */
    DESPACHO
}