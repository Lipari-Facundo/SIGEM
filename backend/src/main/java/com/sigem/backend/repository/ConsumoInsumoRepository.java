package com.sigem.backend.repository;

import com.sigem.backend.model.ConsumoInsumo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ConsumoInsumoRepository extends JpaRepository<ConsumoInsumo, Long> {

    List<ConsumoInsumo> findByMovilIdOrderByFechaDesc(Long movilId);

    /** Consumos que registró un enfermero, en cualquier móvil (su historial de uso). */
    List<ConsumoInsumo> findByEnfermeroIdOrderByFechaDesc(Long enfermeroId);

    List<ConsumoInsumo> findByMovilIdAndFechaBetweenOrderByFechaDesc(
            Long movilId, LocalDateTime desde, LocalDateTime hasta);

    /** Fecha, categoría, insumo, unidades y móvil (sin personal ni incidente), para el Asistente IA. */
    @Query("SELECT c.fecha, i.categoria, i.nombre, c.cantidad, mv.numeroInterno FROM ConsumoInsumo c JOIN c.insumo i " +
           "LEFT JOIN c.movil mv WHERE c.fecha >= :desde AND c.fecha < :hasta")
    List<Object[]> listarParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
