package com.sigem.backend.repository;

import com.sigem.backend.model.EstadoIncidente;
import com.sigem.backend.model.Incidente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface IncidenteRepository extends JpaRepository<Incidente, Long> {

        List<Incidente> findByEstadoOrderByFechaAsignacionAsc(EstadoIncidente estado);

    List<Incidente> findByAsignadoAUsernameOrderByFechaAsignacionDesc(String username);

    Optional<Incidente> findByIdAndAsignadoAUsername(Long id, String username);

    boolean existsByAsignadoAIdAndEstadoIn(Long enfermeroId, List<EstadoIncidente> estados);

    List<Incidente> findByAsignadoAIdAndEstadoIn(Long enfermeroId, List<EstadoIncidente> estados);

    // Seguimiento: más recientes primero; los que no tienen fecha de asignación van al final.
    @Query("SELECT i FROM Incidente i ORDER BY i.fechaAsignacion DESC NULLS LAST, i.id DESC")
    List<Incidente> listarParaSeguimiento();

    Optional<Incidente> findFirstByAsignadoAIdAndEstadoInOrderByFechaAsignacionDesc(
            Long enfermeroId, List<EstadoIncidente> estados);

    @Query(value = "SELECT COALESCE(MAX(CAST(numero_incidente AS bigint)), 0) FROM incidentes", nativeQuery = true)
    Long findMaxNumeroIncidente();

    @Query("SELECT i FROM Incidente i " +
           "WHERE i.creadoPor.id = :userId OR i.asignadoA.id = :userId " +
           "ORDER BY i.fechaAsignacion DESC")
    List<Incidente> findByCreadoPorIdOrAsignadoAId(@Param("userId") Long userId);

    @Query("SELECT i.prioridad, COUNT(i) FROM Incidente i GROUP BY i.prioridad")
    List<Object[]> countByPriority();

    @Query("SELECT i.estado, COUNT(i) FROM Incidente i GROUP BY i.estado")
    List<Object[]> countByStatus();

    // Atenciones del día para el enfermero — para la tabla resumen de guardia
    @Query("SELECT i FROM Incidente i WHERE i.asignadoA.username = :username " +
           "AND i.fechaAsignacion >= :inicioDia AND i.fechaAsignacion <= :finDia " +
           "ORDER BY i.fechaAsignacion DESC")
    List<Incidente> findAtencionesDel(
            @Param("username") String username,
            @Param("inicioDia") LocalDateTime inicioDia,
            @Param("finDia") LocalDateTime finDia
    );

    @Query(value = "SELECT DATE_TRUNC('day', fecha_asignacion) AS period, COUNT(*) AS count " +
            "FROM incidentes " +
            "WHERE fecha_asignacion >= COALESCE(:start, fecha_asignacion) " +
            "AND fecha_asignacion <= COALESCE(:end, fecha_asignacion) " +
            "GROUP BY DATE_TRUNC('day', fecha_asignacion) ORDER BY period", nativeQuery = true)
    List<Object[]> countByDay(@Param("start") java.time.LocalDateTime start, @Param("end") java.time.LocalDateTime end);

    @Query(value = "SELECT m.numero_interno AS name, COUNT(*) AS count " +
            "FROM incidentes i JOIN moviles m ON i.movil_id = m.id " +
            "WHERE i.fecha_asignacion >= COALESCE(:start, i.fecha_asignacion) " +
            "AND i.fecha_asignacion <= COALESCE(:end, i.fecha_asignacion) " +
            "GROUP BY m.numero_interno ORDER BY count DESC, m.numero_interno LIMIT 6", nativeQuery = true)
    List<Object[]> countByVehicle(@Param("start") java.time.LocalDateTime start, @Param("end") java.time.LocalDateTime end);

    @Query(value = "SELECT motivo AS name, COUNT(*) AS count " +
            "FROM incidentes " +
            "WHERE fecha_asignacion >= COALESCE(:start, fecha_asignacion) " +
            "AND fecha_asignacion <= COALESCE(:end, fecha_asignacion) " +
            "GROUP BY motivo ORDER BY count DESC, motivo LIMIT 6", nativeQuery = true)
    List<Object[]> countByMotive(@Param("start") java.time.LocalDateTime start, @Param("end") java.time.LocalDateTime end);

    @Query(value = "SELECT COUNT(*) FROM incidentes " +
            "WHERE fecha_asignacion >= COALESCE(:start, fecha_asignacion) " +
            "AND fecha_asignacion <= COALESCE(:end, fecha_asignacion)", nativeQuery = true)
    Long countIncidentsInRange(@Param("start") java.time.LocalDateTime start, @Param("end") java.time.LocalDateTime end);

    @Query(value = "SELECT COUNT(DISTINCT movil_id) FROM incidentes " +
            "WHERE fecha_asignacion >= COALESCE(:start, fecha_asignacion) " +
            "AND fecha_asignacion <= COALESCE(:end, fecha_asignacion)", nativeQuery = true)
    Long countVehiclesWithIncidents(@Param("start") java.time.LocalDateTime start, @Param("end") java.time.LocalDateTime end);

    @Query(value = "SELECT motivo, COUNT(*) AS count FROM incidentes " +
            "WHERE fecha_asignacion >= COALESCE(:start, fecha_asignacion) " +
            "AND fecha_asignacion <= COALESCE(:end, fecha_asignacion) " +
            "GROUP BY motivo ORDER BY count DESC LIMIT 1", nativeQuery = true)
    List<Object[]> findTopMotive(@Param("start") java.time.LocalDateTime start, @Param("end") java.time.LocalDateTime end);

    @Query(value = "SELECT DATE_TRUNC('day', fecha_asignacion) AS period, COUNT(*) AS count FROM incidentes " +
            "WHERE fecha_asignacion >= COALESCE(:start, fecha_asignacion) " +
            "AND fecha_asignacion <= COALESCE(:end, fecha_asignacion) " +
            "GROUP BY DATE_TRUNC('day', fecha_asignacion) ORDER BY count DESC LIMIT 1", nativeQuery = true)
    List<Object[]> findPeakDay(@Param("start") java.time.LocalDateTime start, @Param("end") java.time.LocalDateTime end);

    @Query(value = "SELECT COUNT(*) FROM moviles WHERE estado_movil = 'OPERATIVO'", nativeQuery = true)
    Long countActiveVehicles();

    /** Fecha, prioridad, estado y número interno del móvil (sin texto libre ni personas), para el Asistente IA. */
    @Query("SELECT i.fechaAsignacion, i.prioridad, i.estado, m.numeroInterno, m.baseOperativa, " +
           "d.nombre, d.apellido, gd.turno, gd.fechaInicio FROM Incidente i LEFT JOIN i.movil m " +
           "LEFT JOIN i.guardiaDespacho gd LEFT JOIN gd.enfermero d " +
           "WHERE i.fechaAsignacion >= :desde AND i.fechaAsignacion < :hasta")
    List<Object[]> listarParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    /** Asignación, llegada y cierre (para los tiempos), prioridad, estado, móvil y base, para el Asistente IA. */
    @Query("SELECT i.fechaAsignacion, i.fechaLlegadaLugar, i.fechaCierre, i.prioridad, i.estado, m.numeroInterno, " +
           "m.baseOperativa FROM Incidente i LEFT JOIN i.movil m " +
           "WHERE i.fechaAsignacion >= :desde AND i.fechaAsignacion < :hasta")
    List<Object[]> listarTiemposParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
