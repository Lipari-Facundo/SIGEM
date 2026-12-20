package com.sigem.backend.repository;

import com.sigem.backend.model.SolicitudReposicionItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface SolicitudReposicionItemRepository extends JpaRepository<SolicitudReposicionItem, Long> {
    @EntityGraph(attributePaths = {"insumo"})
    List<SolicitudReposicionItem> findBySolicitudId(Long solicitudId);
    @EntityGraph(attributePaths = {"insumo"})
    List<SolicitudReposicionItem> findBySolicitudIdIn(List<Long> solicitudIds);

    /**
     * Cantidades pedidas y entregadas de cada ítem, con datos de su solicitud y la categoría, para el Asistente IA.
     * Sin los equipos reutilizables: no se entregan por reposición y no cuentan para completar la solicitud.
     */
    @Query("SELECT s.fecha, s.estado, s.esInterna, mv.numeroInterno, s.prioridad, ins.categoria, " +
           "it.cantidadSolicitada, it.cantidadEntregada FROM SolicitudReposicionItem it JOIN it.solicitud s " +
           "JOIN it.insumo ins LEFT JOIN s.movil mv WHERE s.fecha >= :desde AND s.fecha < :hasta " +
           "AND (ins.tipo IS NULL OR ins.tipo <> com.sigem.backend.model.TipoInsumo.REUTILIZABLE)")
    List<Object[]> listarParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
