import { useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import { conectarTiempoReal } from '../services/tiempoReal';

/** Mantiene abierto el canal de tiempo real mientras haya una sesión iniciada. */
export default function TiempoReal() {
  const { user } = useAuth();
  const username = user?.username;
  // Con contraseña temporal el backend rechaza el canal (403); al cambiarla se vuelve a conectar.
  const debeCambiarPassword = Boolean(user?.debeCambiarPassword);
  useEffect(() => {
    if (!username || debeCambiarPassword) return undefined;
    return conectarTiempoReal();
  }, [username, debeCambiarPassword]);
  return null;
}
