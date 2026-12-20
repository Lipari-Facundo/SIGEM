import { useEffect } from 'react';
import { useAuth } from '../context/AuthContext';
import { conectarTiempoReal } from '../services/tiempoReal';

/** Mantiene abierto el canal de tiempo real mientras haya una sesión iniciada. */
export default function TiempoReal() {
  const { user } = useAuth();
  const username = user?.username;
  useEffect(() => {
    if (!username) return undefined;
    return conectarTiempoReal();
  }, [username]);
  return null;
}
