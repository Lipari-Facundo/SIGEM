package com.sigem.backend.repository;

import com.sigem.backend.model.Usuario;
import com.sigem.backend.model.Rol;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByUsername(String username);

    Optional<Usuario> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByDni(String dni);

    List<Usuario> findByNombreContainingIgnoreCaseOrApellidoContainingIgnoreCaseOrDniContaining(String nombre, String apellido, String dni);

    List<Usuario> findByRolAndActivoTrueAndDisponibleTrueOrderByApellidoAscNombreAsc(Rol rol);

    List<Usuario> findByRolOrderByApellidoAscNombreAsc(Rol rol);

    /**
     * true si el usuario figura en algún registro operativo (tablas con FK a usuarios).
     * Esos usuarios no se borran: se dan de baja para conservar el historial de los informes.
     */
    @Query(nativeQuery = true, value = """
            SELECT CASE WHEN
                   EXISTS (SELECT 1 FROM guardias WHERE enfermero_id = :id)
                OR EXISTS (SELECT 1 FROM incidentes WHERE asignado_a_id = :id OR creado_por_id = :id)
                OR EXISTS (SELECT 1 FROM incidente_historial_asignacion WHERE enfermero_id = :id)
                OR EXISTS (SELECT 1 FROM notificaciones WHERE usuario_id = :id)
                OR EXISTS (SELECT 1 FROM solicitud_reposicion WHERE enfermero_id = :id
                           OR usuario_excepcion_control_id = :id OR usuario_ultima_gestion_id = :id)
                OR EXISTS (SELECT 1 FROM solicitud_reposicion_gestion WHERE coordinador_id = :id)
                OR EXISTS (SELECT 1 FROM consumo_insumo WHERE enfermero_id = :id OR usuario_excepcion_control_id = :id)
                OR EXISTS (SELECT 1 FROM control_movil WHERE enfermero_id = :id)
                OR EXISTS (SELECT 1 FROM movimiento_deposito_central WHERE usuario_id = :id)
                OR EXISTS (SELECT 1 FROM asignaciones_equipos WHERE coordinador_id = :id)
                OR EXISTS (SELECT 1 FROM movimientos_equipos WHERE actor_id = :id OR responsable_id = :id)
                OR EXISTS (SELECT 1 FROM mantenimientos_equipos WHERE actor_id = :id OR responsable_id = :id)
            THEN TRUE ELSE FALSE END
            """)
    boolean tieneHistorial(@Param("id") Long id);

    /** Guardia ACTIVA o incidentes sin cerrar asignados: no se puede dar de baja hasta resolverlos. */
    @Query(nativeQuery = true, value = """
            SELECT CASE WHEN
                EXISTS (SELECT 1 FROM guardias WHERE enfermero_id = :id AND estado = 'ACTIVA')
                OR EXISTS (SELECT 1 FROM incidentes WHERE asignado_a_id = :id
                           AND estado IN ('PENDIENTE', 'EN_PROCESO', 'PENDIENTE_REASIGNACION'))
            THEN TRUE ELSE FALSE END
            """)
    boolean tieneTrabajoEnCurso(@Param("id") Long id);
}
