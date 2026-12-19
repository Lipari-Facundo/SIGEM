import { formatearFechaHora, formatearSoloFecha } from '../../utils/fechas';

// Nombres en español de las dimensiones del catálogo (CatalogoMetricasIa en el backend).
const DIMENSIONES = {
  dia: 'día',
  semana: 'semana',
  mes: 'mes',
  prioridad: 'prioridad',
  estado: 'estado',
  tipo_equipo: 'tipo de equipo',
  categoria: 'categoría',
  situacion_stock: 'situación de stock',
  tipo_solicitud: 'tipo de pedido',
  movil: 'móvil',
  insumo: 'insumo',
  persona: 'persona',
  tipo_guardia: 'tipo de guardia',
  rol: 'rol',
  dia_semana: 'día de la semana',
  franja_horaria: 'franja horaria',
  hora: 'hora',
  asignacion: 'asignación',
  base: 'base operativa',
  tipo_movil: 'tipo de móvil',
  turno: 'turno',
  cierre: 'cierre de la guardia',
  excedida: 'turno excedido',
  tipo_movimiento: 'tipo de movimiento',
  tipo_asignacion: 'tipo de evento',
  resultado: 'resultado',
  tipo_mantenimiento: 'tipo de mantenimiento',
};

const legible = (codigo) => {
  const texto = String(codigo ?? '').replace(/_/g, ' ').toLowerCase();
  return texto.charAt(0).toUpperCase() + texto.slice(1);
};

/**
 * Una línea por métrica usada: nombre, agrupación, filtros y período. La usan el detalle
 * desplegable, el PDF y la hoja "Resumen" del Excel, así los tres dicen lo mismo.
 */
export function describirMetricas(metricasUsadas = []) {
  return metricasUsadas.map((m) => {
    const agrupado = (m.agruparPor || []).map((d) => DIMENSIONES[d] || d).join(' y ');
    const filtros = Object.entries(m.filtros || {})
      .map(([dim, valor]) => `${legible(DIMENSIONES[dim] || dim)}: ${legible(valor)}`)
      .join(', ');
    const periodo = m.desde || m.hasta
      ? `${m.desde ? formatearSoloFecha(m.desde) : 'inicio'} al ${m.hasta ? formatearSoloFecha(m.hasta) : 'hoy'}`
      : 'estado actual';
    return {
      nombre: m.nombre || m.metrica,
      agrupado: agrupado || '—',
      filtros: filtros || 'sin filtros',
      periodo,
    };
  });
}

export const textoCalculadoEn = (calculadoEn) => (calculadoEn ? formatearFechaHora(calculadoEn) : '');

/** Aviso que acompaña a todo informe, en pantalla, en el PDF y en el Excel. */
export const AVISO_INFORME = 'Las tablas salen de la base de SIGEM; el análisis lo escribió la IA. Verificá las cifras antes de decidir. '
  + 'En las métricas de incidentes, los grupos de 1 o 2 casos se muestran como "menos de 3".';
