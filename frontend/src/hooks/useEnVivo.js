import { useEffect, useRef } from 'react';
import { EVENTO_TIEMPO_REAL } from '../services/tiempoReal';

const ESPERA_MS = 400;

/**
 * Llama a `recargar` cuando el servidor avisa que cambió alguno de `recursos`
 * ("incidentes", "guardias", "inventario", ...) o cuando el canal se reconecta.
 * Varios avisos seguidos se juntan en una sola recarga.
 */
export default function useEnVivo(recursos, recargar, activo = true) {
  const recargarRef = useRef(recargar);
  useEffect(() => {
    recargarRef.current = recargar;
  }, [recargar]);

  const clave = recursos.join(',');
  useEffect(() => {
    if (!activo) return undefined;
    const lista = clave.split(',');
    let temporizador = null;
    const alEvento = (event) => {
      const { tipo, recurso } = event.detail || {};
      if (tipo !== 'reconectado' && !(tipo === 'datos' && lista.includes(recurso))) return;
      window.clearTimeout(temporizador);
      temporizador = window.setTimeout(() => recargarRef.current?.(), ESPERA_MS);
    };
    window.addEventListener(EVENTO_TIEMPO_REAL, alEvento);
    return () => {
      window.clearTimeout(temporizador);
      window.removeEventListener(EVENTO_TIEMPO_REAL, alEvento);
    };
  }, [clave, activo]);
}
