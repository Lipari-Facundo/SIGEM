package com.sigem.backend.repository;

import java.time.LocalDateTime;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sigem.backend.model.IncidenteHistorialAsignacion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface IncidenteHistorialAsignacionRepository
        extends JpaRepository<IncidenteHistorialAsignacion, Long> {

    List<IncidenteHistorialAsignacion> findByIncidenteIdOrderByFechaDesc(Long incidenteId);

    /** Fecha, tipo y móvil de cada evento de asignación en [desde, hasta) (UTC): sin motivos ni personas. */
    @Query("SELECT h.fecha, h.tipo, mv.numeroInterno FROM IncidenteHistorialAsignacion h LEFT JOIN h.movil mv " +
           "WHERE h.fecha >= :desde AND h.fecha < :hasta")
    List<Object[]> listarParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
