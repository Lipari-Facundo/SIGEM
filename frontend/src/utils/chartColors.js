/**
 * Colores de gráficos. Recharts dibuja SVG y no siempre resuelve var(--...) en atributos,
 * así que acá van los mismos valores que styles/tokens.css, en hex.
 * Reglas: una sola serie = un solo color; los colores por estado tienen significado fijo.
 * Estos son los del tema claro (los usa también el PDF, que siempre sale claro). En pantalla,
 * los gráficos toman los del tema activo con paletaGrafico(useTema().tema).
 */
export const CHART = {
  primario: '#1b6b6b',
  primarioSuave: '#def4f3',
  texto: '#0f2a30',
  eje: '#4d6d75',
  grilla: '#e5eff0',
  cursor: '#eef6f6',
};

/** Series categóricas sin significado propio, en orden: tonos bien distintos entre sí
 *  (todos con contraste ≥ 3:1 sobre el fondo de la tarjeta). El rojo queda reservado a "alta / fuera de servicio". */
export const SERIES = ['#1b6b6b', '#166aab', '#a96a00', '#7a5ea8', '#b8487a', '#4f7d1f', '#2f8f84', '#5b6b7a'];

/** Colores con significado (estado de móvil, prioridad de incidente). */
export const COLOR_ESTADO = {
  OPERATIVO: '#1f7d43',
  EN_SERVICIO: '#166aab',
  EN_TRASLADO: '#3a9c8f',
  EN_MANTENIMIENTO: '#965a00',
  FUERA_DE_SERVICIO: '#b91f1f',
  ALTA: '#b91f1f',
  MEDIA: '#965a00',
  BAJA: '#1f7d43',
};

export function colorDe(clave, indice = 0) {
  return COLOR_ESTADO[clave] || SERIES[indice % SERIES.length];
}

/** Mismos roles, aclarados para fondo oscuro (valores de :root[data-theme="dark"] en tokens.css). */
const CHART_OSCURO = {
  primario: '#4cb8ac',
  primarioSuave: '#16393a',
  texto: '#e3eff0',
  eje: '#aac3c7',
  grilla: '#27444a',
  cursor: '#1d3539',
};
const SERIES_OSCURO = ['#4cb8ac', '#5aa9e6', '#e0a23c', '#b494e0', '#e57fae', '#93c45a', '#7fd1c4', '#9fb0bf'];
const COLOR_ESTADO_OSCURO = {
  OPERATIVO: '#4cbb78',
  EN_SERVICIO: '#5aa9e6',
  EN_TRASLADO: '#7fd1c4',
  EN_MANTENIMIENTO: '#e0a23c',
  FUERA_DE_SERVICIO: '#f0736b',
  ALTA: '#f0736b',
  MEDIA: '#e0a23c',
  BAJA: '#4cbb78',
};

const crearPaleta = (chart, series, estado) => ({
  ...chart,
  estado,
  colorDe: (clave, indice = 0) => estado[clave] || series[indice % series.length],
  serie: (indice) => series[indice % series.length],
});
const PALETA_CLARA = crearPaleta(CHART, SERIES, COLOR_ESTADO);
const PALETA_OSCURA = crearPaleta(CHART_OSCURO, SERIES_OSCURO, COLOR_ESTADO_OSCURO);

/** Colores de gráficos del tema activo: { primario, texto, eje, grilla, cursor, estado, colorDe }. */
export const paletaGrafico = (tema) => (tema === 'oscuro' ? PALETA_OSCURA : PALETA_CLARA);
