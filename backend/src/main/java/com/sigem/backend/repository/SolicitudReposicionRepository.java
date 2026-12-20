package com.sigem.backend.repository;

import com.sigem.backend.model.EstadoReposicion;
import com.sigem.backend.model.SolicitudReposicion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SolicitudReposicionRepository extends JpaRepository<SolicitudReposicion, Long> {
    List<SolicitudReposicion> findByEnfermeroUsernameOrderByFechaDesc(String username);
    @EntityGraph(attributePaths = {"movil", "guardia", "usuarioUltimaGestion", "usuarioExcepcionControl"})
    List<SolicitudReposicion> findByEnfermeroUsernameAndEsInternaFalseOrderByFechaDesc(String username);
    @EntityGraph(attributePaths = {"movil", "guardia", "usuarioUltimaGestion", "usuarioExcepcionControl"})
    List<SolicitudReposicion> findByEsInternaTrueAndArchivadoFalseOrderByFechaDesc();
    @EntityGraph(attributePaths = {"movil", "guardia", "usuarioUltimaGestion", "usuarioExcepcionControl"})
    List<SolicitudReposicion> findByEsInternaTrueAndArchivadoTrueOrderByFechaDesc();
    List<SolicitudReposicion> findByEstadoOrderByFechaDesc(EstadoReposicion estado);
    List<SolicitudReposicion> findByEstadoInOrderByFechaDesc(List<EstadoReposicion> estados);
    @EntityGraph(attributePaths = {"movil", "guardia", "usuarioUltimaGestion", "usuarioExcepcionControl"})
    List<SolicitudReposicion> findByEstadoInAndEsInternaFalseAndArchivadoFalseOrderByFechaDesc(
            List<EstadoReposicion> estados);
    @EntityGraph(attributePaths = {"movil", "guardia", "usuarioUltimaGestion", "usuarioExcepcionControl"})
    List<SolicitudReposicion> findByEsInternaFalseAndArchivadoFalseOrderByFechaDesc();
    @EntityGraph(attributePaths = {"movil", "guardia", "usuarioUltimaGestion", "usuarioExcepcionControl"})
    List<SolicitudReposicion> findByEnfermeroUsernameAndEsInternaFalseAndArchivadoEnfermeroOrderByFechaDesc(
            String username, boolean archivadoEnfermero);

    @EntityGraph(attributePaths = {"movil", "guardia", "usuarioUltimaGestion", "usuarioExcepcionControl"})
    List<SolicitudReposicion> findByEsInternaFalseAndArchivadoTrueOrderByFechaDesc();

    @EntityGraph(attributePaths = {"movil", "guardia", "usuarioUltimaGestion", "usuarioExcepcionControl"})
    List<SolicitudReposicion> findByEsInternaTrueOrderByFechaDesc();

    Optional<SolicitudReposicion> findByIdAndEnfermeroUsername(Long id, String username);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select solicitud from SolicitudReposicion solicitud where solicitud.id = :id")
    Optional<SolicitudReposicion> findByIdForUpdate(@Param("id") Long id);


    /** Pedido, última gestión, estado, tipo, móvil y prioridad de las solicitudes del rango, para el Asistente IA. */
    @Query("SELECT s.fecha, s.fechaUltimaGestion, s.estado, s.esInterna, mv.numeroInterno, s.prioridad " +
           "FROM SolicitudReposicion s LEFT JOIN s.movil mv WHERE s.fecha >= :desdeIa AND s.fecha < :hastaIa")
    List<Object[]> listarGestionParaMetricas(@Param("desdeIa") java.time.LocalDateTime desde,
                                             @Param("hastaIa") java.time.LocalDateTime hasta);
}
