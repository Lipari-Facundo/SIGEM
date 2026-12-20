import api from './api';

/**
 * Canal de tiempo real (SSE en /api/eventos). Se abre con fetch y no con EventSource porque
 * EventSource no puede mandar el token. Cada evento se reenvía a la ventana como
 * "sigem:tiempo-real" con { tipo, recurso }; las pantallas se suscriben con useEnVivo.
 */
export const EVENTO_TIEMPO_REAL = 'sigem:tiempo-real';

const ESPERA_MINIMA_MS = 2000;
const ESPERA_MAXIMA_MS = 30000;

const urlEventos = () => `${String(api.defaults.baseURL || '').replace(/\/$/, '')}/eventos`;

function emitir(detalle) {
  window.dispatchEvent(new CustomEvent(EVENTO_TIEMPO_REAL, { detail: detalle }));
}

/** Procesa un bloque SSE ("event: x\ndata: {...}") y emite su contenido. */
function procesarBloque(bloque) {
  const datos = bloque.split('\n')
    .filter((linea) => linea.startsWith('data:'))
    .map((linea) => linea.slice(5).trim())
    .join('\n');
  if (!datos) return;
  try {
    emitir(JSON.parse(datos));
  } catch {
    // Bloque incompleto o ajeno: se ignora.
  }
}

/** Abre el canal y lo mantiene abierto (reconecta solo). Devuelve la función para cerrarlo. */
export function conectarTiempoReal() {
  let cerrado = false;
  let controlador = null;
  let espera = ESPERA_MINIMA_MS;
  let temporizador = null;

  const reintentar = () => {
    if (cerrado) return;
    temporizador = window.setTimeout(abrir, espera);
    espera = Math.min(espera * 2, ESPERA_MAXIMA_MS);
  };

  async function abrir() {
    const token = localStorage.getItem('token');
    if (cerrado || !token) return;
    controlador = new AbortController();
    try {
      const respuesta = await fetch(urlEventos(), {
        headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
        signal: controlador.signal,
        cache: 'no-store',
      });
      // Sin sesión válida no se insiste: el resto de la app ya lleva al login.
      if (respuesta.status === 401 || respuesta.status === 403) return;
      if (!respuesta.ok || !respuesta.body) throw new Error(`HTTP ${respuesta.status}`);
      espera = ESPERA_MINIMA_MS;
      // Al reconectar, las pantallas recargan por si algo cambió mientras el canal estuvo cortado.
      emitir({ tipo: 'reconectado' });
      const lector = respuesta.body.getReader();
      const decodificador = new TextDecoder();
      let pendiente = '';
      for (;;) {
        const { done, value } = await lector.read();
        if (done) break;
        pendiente += decodificador.decode(value, { stream: true }).replace(/\r/g, '');
        let corte = pendiente.indexOf('\n\n');
        while (corte !== -1) {
          procesarBloque(pendiente.slice(0, corte));
          pendiente = pendiente.slice(corte + 2);
          corte = pendiente.indexOf('\n\n');
        }
      }
    } catch {
      // Red caída, servidor reiniciado o canal cerrado: se reintenta abajo.
    }
    reintentar();
  }

  abrir();
  return () => {
    cerrado = true;
    window.clearTimeout(temporizador);
    controlador?.abort();
  };
}
