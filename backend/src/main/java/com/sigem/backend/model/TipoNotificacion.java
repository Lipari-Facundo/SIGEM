package com.sigem.backend.model;

public enum TipoNotificacion {
    INCIDENTE_ASIGNADO,
    INCIDENTE_RECHAZADO,
    INCIDENTE_REASIGNADO,
    INCIDENTE_CANCELADO,
    /** El despachador cambió datos de un incidente asignado (prioridad, ubicación, motivo, paciente). */
    INCIDENTE_MODIFICADO,
    /** El enfermero aceptó el incidente: aviso al despachador que lo registró. */
    INCIDENTE_ACEPTADO,
    /** El enfermero llegó al lugar: aviso al despachador. */
    INCIDENTE_LLEGADA,
    /** El enfermero finalizó la atención: aviso al despachador. */
    INCIDENTE_FINALIZADO,
    REPOSICION_ENTREGADA,
    /** La Coordinación rechazó el pedido de reposición del móvil: aviso al enfermero con el motivo. */
    REPOSICION_RECHAZADA,
    SOLICITUD_REPOSICION_NUEVA,
    ALERTA_SISTEMA,
    GUARDIA_CERRADA_AUTOMATICAMENTE,
    GUARDIA_TURNO_EXCEDIDO,
    INCIDENTE_DEVUELTO_FIN_TURNO
}