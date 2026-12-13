package com.sigem.backend.repository;

import com.sigem.backend.model.Guardia;
import com.sigem.backend.model.GuardiaEstado;
import com.sigem.backend.model.TipoGuardia;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
