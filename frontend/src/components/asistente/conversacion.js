// Conversación del Asistente IA: solo en memoria del navegador.

/** Mensajes que viajan al servidor: los últimos 10 (el backend rechaza más). */
const MAX_MENSAJES = 10;
export const MAX_LARGO = 2000;

let ultimoId = 0;
export const nuevoId = () => {
  ultimoId += 1;
  return ultimoId;
};

/** Arma el pedido con los últimos mensajes de la conversación (sin los avisos de error). */
export function pedidoDesdeConversacion(mensajes, desde, hasta) {
  const conversacion = mensajes
    .filter((m) => !m.error)
    .map((m) => {
      if (m.rol === 'usuario') return { rol: 'usuario', contenido: m.contenido.slice(0, MAX_LARGO) };
      const r = m.respuesta;
      return { rol: 'asistente', contenido: (r?.mensaje || '').slice(0, MAX_LARGO) || '(sin texto)' };
    })
    .slice(-MAX_MENSAJES);
  return { mensajes: conversacion, desde: desde || null, hasta: hasta || null };
}
