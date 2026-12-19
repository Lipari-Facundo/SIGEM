package com.sigem.backend.repository;

import java.time.LocalDateTime;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sigem.backend.model.ControlMovil;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ControlMovilRepository extends JpaRepository<ControlMovil, Long> {

    List<ControlMovil> findByEnfermeroUsernameOrderByFechaDesc(String username);

    List<ControlMovil> findAllByOrderByFechaDesc();

    List<ControlMovil> findByMovilIdOrderByFechaDesc(Long movilId);

    boolean existsByGuardia_IdAndEnfermero_Id(Long guardiaId, Long enfermeroId);

    @EntityGraph(attributePaths = {"guardia"})
    List<ControlMovil> findByGuardia_IdInOrderByFechaDesc(List<Long> guardiaIds);

    Optional<ControlMovil> findFirstByGuardia_IdOrderByFechaDesc(Long guardiaId);

    /** Fecha, resultado, móvil y faltantes de cada control en [desde, hasta) (UTC): sin observaciones. */
    @Query("SELECT c.fecha, c.resultado, mv.numeroInterno, c.totalFaltantes FROM ControlMovil c LEFT JOIN c.movil mv " +
           "WHERE c.fecha >= :desde AND c.fecha < :hasta")
    List<Object[]> listarParaMetricas(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);
}
