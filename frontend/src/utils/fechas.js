// El backend guarda y envía las fechas en UTC sin zona ("2026-12-07T22:00:00").
// Estas funciones las interpretan como UTC y las muestran en la hora local del navegador.

const TIENE_ZONA = /([zZ]|[+-]\d{2}:?\d{2})$/;

export function parseFechaServidor(valor) {
  if (!valor) return null;
  if (valor instanceof Date) return valor;
  const texto = String(valor);
  const fecha = new Date(TIENE_ZONA.test(texto) || texto.length <= 10 ? texto : `${texto}Z`);
  return Number.isNaN(fecha.getTime()) ? null : fecha;
}

export function formatearFechaHora(valor) {
  const fecha = parseFechaServidor(valor);
  return fecha ? fecha.toLocaleString('es-AR', { dateStyle: 'short', timeStyle: 'short' }) : '—';
}

export function formatearHora(valor) {
  const fecha = parseFechaServidor(valor);
  return fecha ? fecha.toLocaleTimeString('es-AR', { hour: '2-digit', minute: '2-digit' }) : '—';
}

/** Diferencia en minutos entre el reloj del navegador y la hora del servidor (positivo = navegador adelantado). */
export function desfasajeMinutos(ahoraServidorIso) {
  const servidor = parseFechaServidor(ahoraServidorIso);
  if (!servidor) return 0;
  return Math.round((Date.now() - servidor.getTime()) / 60000);
}
