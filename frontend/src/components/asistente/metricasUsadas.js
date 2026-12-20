import { formatearFechaHora } from '../../utils/fechas';

export const textoCalculadoEn = (calculadoEn) => (calculadoEn ? formatearFechaHora(calculadoEn) : '');

/** Aviso que acompaña a todo informe, en pantalla, en el PDF y en el Excel. */
export const AVISO_INFORME = 'Las tablas salen de la base de SIGEM; el análisis lo escribió la IA. Verificá las cifras antes de decidir.';
