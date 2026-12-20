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
      if (r?.tipo === 'informe') {
        // De un informe viaja solo su especificación (métricas, filtros y período), nunca las filas.
        return {
          rol: 'asistente',
          contenido: `Informe: ${r.titulo}`.slice(0, MAX_LARGO),
          informe: {
            titulo: (r.titulo || '').slice(0, 200),
            consultas: (r.metricasUsadas || []).slice(0, 6).map((c) => ({
              metrica: c.metrica, agruparPor: c.agruparPor, filtros: c.filtros, desde: c.desde, hasta: c.hasta,
            })),
          },
        };
      }
      return { rol: 'asistente', contenido: (r?.mensaje || '').slice(0, MAX_LARGO) || '(sin texto)' };
    })
    .slice(-MAX_MENSAJES);
  return { mensajes: conversacion, desde: desde || null, hasta: hasta || null };
}
