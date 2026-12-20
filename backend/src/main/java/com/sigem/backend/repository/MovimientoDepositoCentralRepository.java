package com.sigem.backend.repository;

import java.time.LocalDateTime;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sigem.backend.model.MovimientoDepositoCentral;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MovimientoDepositoCentralRepository extends JpaRepository<MovimientoDepositoCentral, Long> {

    List<MovimientoDepositoCentral> findTop200ByOrderByFechaDesc();

    @EntityGraph(attributePaths = {"stock", "stock.insumo"})
    List<MovimientoDepositoCentral> findBySolicitudIdOrderByFechaAsc(Long solicitudId);
    @EntityGraph(attributePaths = {"stock", "stock.insumo"})
    List<MovimientoDepositoCentral> findBySolicitudIdInOrderByFechaAsc(List<Long> solicitudIds);

    /** Fecha, tipo, categoría, insumo y cantidad de cada movimiento del depósito en [desde, hasta) (UTC). */
    @Query("SELECT m.fecha, m.tipo, i.categoria, i.nombre, m.cantidad FROM MovimientoDepositoCentral m " +
           "JOIN m.stock s JOIN s.insumo i WHERE m.fecha >= :desde AND m.fecha < :hasta")
    List<Object[]> listarParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
