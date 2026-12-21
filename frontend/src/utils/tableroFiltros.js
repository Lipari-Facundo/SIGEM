import { etiquetaBaseMovil } from './moviles';

// Clave del móvil en filtros y gráficos: "Base Central - M-01" (null si el incidente no tiene móvil).
export const etiquetaMovil = (inc) => (inc?.movil ? etiquetaBaseMovil(inc.movil) : null);

import { diaLocalServidor, enRangoDias } from './fechas';

/**
 * Filtros por pestaña del Tablero gerencial. Se aplican sobre datos que ya están cargados
 * (sin pedir nada nuevo al servidor) y los usan la pantalla y el PDF.
 */
export const FILTROS_VACIOS = {
  incidentes: { prioridad: '', movil: '' },
  detalle: { prioridad: '', estado: '', texto: '' },
  flota: { estado: '' },
  insumos: { categoria: '', estado: '' },
  equipos: { estado: '', texto: '' },
};

export const hayFiltrosActivos = (filtros) => Object.values(filtros || {}).some((valor) => String(valor || '').trim() !== '');

const nombrePersona = (persona) => `${persona?.nombre || ''} ${persona?.apellido || ''}`.trim();

/** Incidentes del rango de fechas que cumplen prioridad, estado, móvil y texto (los vacíos no filtran). */
export function filtrarIncidentes(incidentes, { desde = '', hasta = '', prioridad = '', estado = '', movil = '', texto = '' } = {}) {
  const consulta = texto.trim().toLowerCase();
  return (incidentes || []).filter((inc) => {
    if (!enRangoDias(diaLocalServidor(inc.fechaAsignacion), desde, hasta)) return false;
    if (prioridad && inc.prioridad !== prioridad) return false;
    if (estado && inc.estado !== estado) return false;
    if (movil && etiquetaMovil(inc) !== movil) return false;
    if (!consulta) return true;
    return [inc.titulo, inc.motivo, inc.ubicacion, inc.pacienteNombre, nombrePersona(inc.asignadoA), nombrePersona(inc.creadoPor)]
      .some((campo) => String(campo || '').toLowerCase().includes(consulta));
  });
}

const topConteos = (incidentes, clave, maximo = 6) => {
  const conteo = new Map();
  incidentes.forEach((inc) => {
    const nombre = clave(inc);
    if (nombre) conteo.set(nombre, (conteo.get(nombre) || 0) + 1);
  });
  return [...conteo.entries()]
    .sort((a, b) => b[1] - a[1] || String(a[0]).localeCompare(String(b[0])))
    .slice(0, maximo)
    .map(([name, count]) => ({ name, count }));
};

const diasEntre = (desde, hasta) => Math.round((new Date(`${hasta}T00:00:00`) - new Date(`${desde}T00:00:00`)) / 86400000) + 1;

/**
 * La misma forma que devuelve /incidentes/dashboard, calculada en el navegador a partir de los
 * incidentes ya filtrados. `activeVehicles` no depende de los filtros: se copia de `base`.
 */
export function serieDesdeIncidentes(incidentes, { desde = '', hasta = '' } = {}, base = {}) {
  const porDia = new Map();
  incidentes.forEach((inc) => {
    const dia = diaLocalServidor(inc.fechaAsignacion);
    if (dia) porDia.set(dia, (porDia.get(dia) || 0) + 1);
  });
  const dias = [...porDia.keys()].sort();
  const overTime = dias.map((dia) => ({ period: `${dia.slice(8, 10)}/${dia.slice(5, 7)}`, count: porDia.get(dia) }));
  const pico = dias.reduce((mejor, dia) => (porDia.get(dia) > (porDia.get(mejor) || 0) ? dia : mejor), '');
  const motives = topConteos(incidentes, (inc) => inc.motivo);
  // Igual que IncidenteService.calculateAveragePerDay: con ambas fechas se promedia sobre el rango;
  // si falta alguna, sobre los días que tuvieron incidentes. Dos decimales.
  let totalDias = desde && hasta ? diasEntre(desde, hasta) : dias.length;
  if (totalDias <= 0) totalDias = dias.length;
  return {
    overTime,
    motives,
    vehicles: topConteos(incidentes, (inc) => etiquetaMovil(inc)),
    totalIncidents: incidentes.length,
    activeVehicles: base.activeVehicles,
    vehiclesWithIncidents: new Set(incidentes.map((inc) => etiquetaMovil(inc)).filter(Boolean)).size,
    mostFrequentMotive: motives[0]?.name || 'N/A',
    peakIncidentDay: pico || 'N/A',
    averageIncidentsPerDay: totalDias ? Math.round((incidentes.length / totalDias) * 100) / 100 : 0,
  };
}

/** Texto para el PDF con los filtros activos: "Prioridad: Alta · Móvil: M-03". */
export function describirFiltros(filtros, etiquetas, formatear = (v) => v) {
  return Object.entries(filtros || {})
    .filter(([, valor]) => String(valor || '').trim() !== '')
    .map(([campo, valor]) => `${etiquetas[campo] || campo}: ${formatear(valor, campo)}`)
    .join(' · ');
}
