import { useEffect, useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { notificacionService } from '../services/api';
import { EVENTO_TIEMPO_REAL } from '../services/tiempoReal';

export default function useNotificaciones() {
  const { user } = useAuth();
  const [notificaciones, setNotificaciones] = useState([]);
  const [noLeidas, setNoLeidas] = useState(0);

  useEffect(() => {
    const puedeRecibirNotificaciones = ['ENF', 'JEF', 'DES'].includes(user?.rol);
    if (!user || !puedeRecibirNotificaciones) {
      setNotificaciones([]);
      setNoLeidas(0);
      return undefined;
    }

    let activo = true;

    const cargar = async () => {
      const resultados = await Promise.allSettled([
        notificacionService.misNotificaciones(),
        notificacionService.contarNoLeidas(),
      ]);

      if (!activo) return;

      const [lista, contador] = resultados;
      if (lista.status === 'fulfilled') {
        setNotificaciones(Array.isArray(lista.value.data) ? lista.value.data : []);
      } else {
        console.error('No se pudieron cargar las notificaciones:', lista.reason);
      }
      if (contador.status === 'fulfilled') {
        setNoLeidas(Number(contador.value.data) || 0);
      } else {
        console.error('No se pudo consultar el contador de notificaciones:', contador.reason);
      }
    };

    cargar();
    // Las notificaciones nacen de acciones de otros roles: cualquier cambio avisado por el canal de
    // tiempo real las vuelve a pedir al momento. El intervalo queda de respaldo si el canal se corta.
    let temporizador = null;
    const alEvento = () => {
      clearTimeout(temporizador);
      temporizador = setTimeout(cargar, 300);
    };
    window.addEventListener(EVENTO_TIEMPO_REAL, alEvento);
    const intervalo = setInterval(() => {
      if (document.visibilityState === 'visible') cargar();
    }, 60000);

    return () => {
      activo = false;
      clearInterval(intervalo);
      clearTimeout(temporizador);
      window.removeEventListener(EVENTO_TIEMPO_REAL, alEvento);
    };
  }, [user]);

  const refrescar = async () => {
    if (!user) return;
    try {
      const [lista, contador] = await Promise.all([
        notificacionService.misNotificaciones(),
        notificacionService.contarNoLeidas(),
      ]);
      setNotificaciones(Array.isArray(lista.data) ? lista.data : []);
      setNoLeidas(Number(contador.data) || 0);
    } catch (error) {
      console.error('No se pudieron refrescar las notificaciones:', error);
    }
  };

  const marcarLeida = async (id) => {
    try {
      await notificacionService.marcarLeida(id);
    } catch (error) {
      console.error('No se pudo marcar la notificación como leída:', error);
      return;
    }
    setNotificaciones(actuales => actuales.map(notificacion => (
      notificacion.id === id ? { ...notificacion, leida: true } : notificacion
    )));
    setNoLeidas(actual => Math.max(0, actual - 1));
  };

  return { notificaciones, noLeidas, refrescar, marcarLeida };
}