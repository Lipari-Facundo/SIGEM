// El backend guarda y envía las fechas en UTC sin zona ("2026-12-07T22:00:00").
// Estas funciones las interpretan como UTC y las muestran en la hora local del navegador.

const TIENE_ZONA = /([zZ]|[+-]\d{2}:?\d{2})$/;
// Fecha sin hora (LocalDate): se arma en hora local para no correrse un día.
const SOLO_FECHA = /^(\d{4})-(\d{2})-(\d{2})$/;

export function parseFechaServidor(valor) {
  if (!valor) return null;
  if (valor instanceof Date) return valor;
  const texto = String(valor);
  const soloFecha = SOLO_FECHA.exec(texto);
  const fecha = soloFecha
    ? new Date(Number(soloFecha[1]), Number(soloFecha[2]) - 1, Number(soloFecha[3]))
    : new Date(TIENE_ZONA.test(texto) ? texto : `${texto}Z`);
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

/**
 * Reemplazo de `new Date(valorDelServidor)` para fechas con hora: las interpreta como UTC.
 * Si el valor falta o no es válido devuelve una fecha inválida (como `new Date(undefined)`).
 */
export function fechaServidor(valor) {
  return parseFechaServidor(valor) ?? new Date(NaN);
}

/**
 * Fechas sin hora ("1990-05-01", LocalDate en el backend). `new Date('1990-05-01')` las toma como
 * medianoche UTC y en Argentina se ven como el día anterior: acá se arman en hora local.
 */
export function formatearSoloFecha(valor, opciones) {
  if (!valor) return '—';
  const fecha = parseFechaServidor(valor);
  return fecha ? fecha.toLocaleDateString('es-AR', opciones) : '—';
}

const dosDigitos = (n) => String(n).padStart(2, '0');

/** Fecha local "YYYY-MM-DD" (sin pasar por UTC como hace toISOString). */
export function isoLocal(fecha) {
  return `${fecha.getFullYear()}-${dosDigitos(fecha.getMonth() + 1)}-${dosDigitos(fecha.getDate())}`;
}

/** Día local ("YYYY-MM-DD") de una fecha del servidor; '' si no hay fecha. */
export function diaLocalServidor(valor) {
  const fecha = parseFechaServidor(valor);
  return fecha ? isoLocal(fecha) : '';
}

/** "YYYY-MM-DD" de hace `dias` días (0 = hoy), en hora local. */
export function haceDiasIso(dias) {
  const fecha = new Date();
  fecha.setDate(fecha.getDate() - dias);
  return isoLocal(fecha);
}

/** true si el día está dentro del rango (límites vacíos = sin límite). */
export function enRangoDias(dia, desde, hasta) {
  if (!dia) return !desde && !hasta;
  return (!desde || dia >= desde) && (!hasta || dia <= hasta);
}
