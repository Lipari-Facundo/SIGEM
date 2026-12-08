/**
 * Colores de gráficos. Recharts dibuja SVG y no siempre resuelve var(--...) en atributos,
 * así que acá van los mismos valores que styles/tokens.css, en hex.
 * Reglas: una sola serie = un solo color; los colores por estado tienen significado fijo.
 */
export const CHART = {
  primario: '#1b6b6b',
  primarioSuave: '#def4f3',
  texto: '#0f2a30',
  eje: '#4d6d75',
  grilla: '#e5eff0',
  cursor: '#eef6f6',
};

/** Series categóricas sin significado propio, en orden. */
export const SERIES = ['#1b6b6b', '#3a9c8f', '#166aab', '#965a00', '#7a5ea8', '#b91f1f'];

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
