package com.sigem.backend.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.sigem.backend.model.StockEstandarMovil;
import com.sigem.backend.model.TipoMovil;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StockEstandarMovilRepository extends JpaRepository<StockEstandarMovil, Long> {

    List<StockEstandarMovil> findByTipoMovil(TipoMovil tipoMovil);

    List<StockEstandarMovil> findByTipoMovilAndInsumo_ActivoTrue(TipoMovil tipoMovil);

    List<StockEstandarMovil> findByTipoMovilAndArchivadoFalseAndInsumo_ActivoTrue(TipoMovil tipoMovil);

    List<StockEstandarMovil> findByTipoMovilAndArchivadoTrueAndInsumo_ActivoTrue(TipoMovil tipoMovil);

    List<StockEstandarMovil> findByInsumo_Id(Long insumoId);

    List<StockEstandarMovil> findByArchivadoFalseAndInsumo_ActivoTrueOrderByInsumo_CategoriaAscInsumo_NombreAscTipoMovilAsc();

    List<StockEstandarMovil> findByArchivadoTrueAndInsumo_ActivoTrueOrderByInsumo_CategoriaAscInsumo_NombreAscTipoMovilAsc();

    List<StockEstandarMovil> findByInsumo_IdAndArchivadoFalse(Long insumoId);

    /** Stock estándar vigente por tipo de móvil (sin equipos reutilizables), para el Asistente IA. */
    @Query("SELECT se.tipoMovil, ins.id, ins.nombre, ins.categoria, se.cantidadRecomendada FROM StockEstandarMovil se " +
           "JOIN se.insumo ins WHERE se.archivado = false AND ins.activo = true " +
           "AND (ins.tipo IS NULL OR ins.tipo <> com.sigem.backend.model.TipoInsumo.REUTILIZABLE)")
    List<Object[]> listarParaMetricas();
}
