import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { useAuth } from './AuthContext';
import useEnVivo from '../hooks/useEnVivo';
import { guardiaService } from '../services/api';
import { comoLista } from '../utils/listas';

const GuardiaCentralContext = createContext(null);

/**
 * Estado de la guardia central del coordinador (JEF). Vive por encima de las rutas: cada pantalla
 * monta su propio menú, y así el dato se conserva al navegar mientras se vuelve a consultar.
 * `guardiaCentral`: true, false o null (todavía no se consultó).
 */
export function GuardiaCentralProvider({ children }) {
  const { user } = useAuth();
  const { pathname } = useLocation();
  const username = user?.rol === 'JEF' ? user.username : null;
  const [estado, setEstado] = useState({ username: null, activa: null });
  const numeroSolicitud = useRef(0);

  const refrescar = useCallback(() => {
    const solicitudActual = ++numeroSolicitud.current;
    if (!username) return;
    const guardar = (calcular) => {
      if (solicitudActual === numeroSolicitud.current) setEstado(calcular);
    };
    guardiaService.listar()
      .then(({ data }) => {
        const activa = comoLista(data).some((g) => g.estado === 'ACTIVA' && g.tipoGuardia === 'CENTRAL');
        guardar(() => ({ username, activa }));
      })
      // Si la consulta falla se conserva el último dato conocido de este usuario
      .catch(() => guardar((previo) => (
        previo.username === username ? previo : { username, activa: false })));
  }, [username]);

  useEffect(() => {
    refrescar();
  }, [refrescar, pathname]);

  useEffect(() => {
    window.addEventListener('sigem:guardia-actualizada', refrescar);
    return () => window.removeEventListener('sigem:guardia-actualizada', refrescar);
  }, [refrescar]);

  // Por ejemplo, el cierre automático de la guardia al terminar el turno
  useEnVivo(['guardias'], refrescar, Boolean(username));

  const guardiaCentral = username && estado.username === username ? estado.activa : null;
  const value = useMemo(() => ({ guardiaCentral }), [guardiaCentral]);

  return <GuardiaCentralContext.Provider value={value}>{children}</GuardiaCentralContext.Provider>;
}

export function useGuardiaCentral() {
  const context = useContext(GuardiaCentralContext);
  if (!context) {
    throw new Error('useGuardiaCentral debe utilizarse dentro de GuardiaCentralProvider');
  }
  return context;
}
