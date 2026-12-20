package com.sigem.backend.repository;

import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.TipoGuardia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface GuardiaRepository extends JpaRepository<Guardia, Long> {

    List<Guardia> findByEnfermeroUsernameOrderByFechaInicioDesc(String username);

    Optional<Guardia> findByIdAndEnfermeroUsername(Long id, String username);

    boolean existsByEnfermeroUsernameAndEstado(String username, GuardiaEstado estado);

    boolean existsByMovilIdAndEstado(Long movilId, GuardiaEstado estado);

    List<Guardia> findByEstadoAndFechaFinProgramadaLessThanEqual(GuardiaEstado estado, java.time.LocalDateTime limite);

    Optional<Guardia> findByEnfermeroUsernameAndEstado(String username, GuardiaEstado estado);

    Optional<Guardia> findByIncidenteExcepcionId(Long incidenteId);

        Optional<Guardia> findByEnfermeroUsernameAndEstadoAndTipoGuardia(
            String username, GuardiaEstado estado, TipoGuardia tipoGuardia);

    List<Guardia> findByEstadoOrderByFechaInicioDesc(GuardiaEstado estado);

    List<Guardia> findByEstadoAndTipoGuardiaOrderByFechaInicioDesc(
            GuardiaEstado estado, TipoGuardia tipoGuardia);

    Optional<Guardia> findByIdAndEstado(Long id, GuardiaEstado estado);

    Optional<Guardia> findByIdAndEstadoAndTipoGuardia(Long id, GuardiaEstado estado, TipoGuardia tipoGuardia);

    /**
     * Inicio, fin, tipo, quién hizo cada guardia y su rol que empezó en [desde, hasta) (UTC), para la métrica de
     * horas de guardia del Asistente IA. Solo usuario, nombre, apellido y rol: ningún otro dato de la persona.
     */
    @Query("SELECT g.fechaInicio, g.fechaFin, g.tipoGuardia, u.username, u.nombre, u.apellido, u.rol, g.turno, " +
           "mv.numeroInterno FROM Guardia g JOIN g.enfermero u LEFT JOIN g.movil mv " +
           "WHERE g.fechaInicio >= :desde AND g.fechaInicio < :hasta")
    List<Object[]> listarParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    /** Inicio, estado, marcas de cierre, tipo, turno, rol y móvil de cada guardia que empezó en [desde, hasta) (UTC). */
    @Query("SELECT g.fechaInicio, g.estado, g.turnoExcedido, g.cierreAutomatico, g.tipoGuardia, g.turno, u.rol, " +
           "mv.numeroInterno FROM Guardia g JOIN g.enfermero u LEFT JOIN g.movil mv " +
           "WHERE g.fechaInicio >= :desde AND g.fechaInicio < :hasta")
    List<Object[]> listarCierresParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    /** Guardias activas ahora: tipo, turno y móvil, sin el personal, para el Asistente IA. */
    @Query("SELECT g.tipoGuardia, g.turno, mv.numeroInterno FROM Guardia g LEFT JOIN g.movil mv " +
           "WHERE g.estado = com.sigem.backend.model.GuardiaEstado.ACTIVA")
    List<Object[]> listarActivasParaMetricas();
}
