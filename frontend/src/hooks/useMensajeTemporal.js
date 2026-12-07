import { useEffect, useState } from 'react';

/**
 * Igual que useState('') para un mensaje de éxito, pero el mensaje se borra solo a los
 * `duracionMs` milisegundos. Cada mensaje nuevo reinicia la cuenta. Los errores no deben
 * usar este hook: tienen que quedar visibles hasta que el usuario los lea.
 */
export default function useMensajeTemporal(duracionMs = 4000) {
  const [mensaje, setMensaje] = useState('');

  useEffect(() => {
    if (!mensaje) return undefined;
    const temporizador = setTimeout(() => setMensaje(''), duracionMs);
    return () => clearTimeout(temporizador);
  }, [mensaje, duracionMs]);

  return [mensaje, setMensaje];
}
