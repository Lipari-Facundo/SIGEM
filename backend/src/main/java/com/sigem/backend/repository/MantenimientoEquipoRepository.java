package com.sigem.backend.repository;

import java.time.LocalDateTime;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sigem.backend.model.MantenimientoEquipo;
import com.sigem.backend.model.TipoMantenimientoEquipo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MantenimientoEquipoRepository extends JpaRepository<MantenimientoEquipo, Long> {
    List<MantenimientoEquipo> findByEquipoIdOrderByFechaRealizacionDescIdDesc(Long equipoId);
    List<MantenimientoEquipo> findAllByOrderByFechaRealizacionDescIdDesc();
    Optional<MantenimientoEquipo> findFirstByEquipoIdAndTipoOrderByFechaRealizacionDescIdDesc(
            Long equipoId, TipoMantenimientoEquipo tipo);
    boolean existsByResponsableId(Long responsableId);
    boolean existsByActorId(Long actorId);

    /** Fecha, tipo y tipo de equipo de cada mantenimiento realizado entre desde y hasta (inclusive). */
    @Query("SELECT m.fechaRealizacion, m.tipo, m.tipoEquipoSnapshot FROM MantenimientoEquipo m " +
           "WHERE m.fechaRealizacion >= :desde AND m.fechaRealizacion <= :hasta")
    List<Object[]> listarParaMetricas(@Param("desde") java.time.LocalDate desde, @Param("hasta") java.time.LocalDate hasta);
}
