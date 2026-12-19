import jsPDF from 'jspdf';
import autoTable from 'jspdf-autotable';
import { ESTILOS_TABLA, bloqueTextoIa, encabezadoInforme, nombreArchivo, pieInforme, tituloSeccion } from '../../utils/pdf';
import { AVISO_INFORME, describirMetricas, textoCalculadoEn } from './metricasUsadas';

const formatoNumero = new Intl.NumberFormat('es-AR');
const celdaPdf = (valor) => (typeof valor === 'number' ? formatoNumero.format(valor) : String(valor ?? ''));
const baseArchivo = (titulo) => `Asistente_IA_${String(titulo || 'Informe').slice(0, 60)}`;

/** HU-05: PDF de un informe del Asistente IA con el encabezado y el pie comunes de SIGEM. */
export function exportarPdf(respuesta, emitidoPor) {
  const doc = new jsPDF({ orientation: 'portrait', unit: 'mm', format: 'a4' });
  let y = encabezadoInforme(doc, 'Asistente IA', [
    ['Informe', respuesta.titulo],
    ['Período', respuesta.periodo],
    ['Calculado', textoCalculadoEn(respuesta.calculadoEn)],
    ['Emitido por', emitidoPor],
  ]);

  (respuesta.secciones || []).forEach((seccion) => {
    y = tituloSeccion(doc, seccion.titulo, y);
    const cuerpo = seccion.filas.length
      ? seccion.filas.map((fila) => fila.map(celdaPdf))
      : [[{ content: 'Sin datos en el período.', colSpan: seccion.columnas.length }]];
    autoTable(doc, {
      ...ESTILOS_TABLA,
      startY: y,
      head: [seccion.columnas],
      body: cuerpo,
      foot: seccion.totales ? [seccion.totales.map(celdaPdf)] : undefined,
      footStyles: { fillColor: [222, 244, 243], textColor: [15, 42, 42], fontStyle: 'bold', fontSize: 8 },
      showFoot: 'lastPage',
      margin: { left: 14, right: 14, bottom: 20 },
    });
    y = doc.lastAutoTable.finalY + 10;
  });

  if (respuesta.analisis) {
    y = bloqueTextoIa(doc, y, 'Análisis (generado con IA)', respuesta.analisis, AVISO_INFORME);
  }

  const metricas = describirMetricas(respuesta.metricasUsadas);
  if (metricas.length) {
    y = tituloSeccion(doc, 'De dónde salen los datos', y);
    autoTable(doc, {
      ...ESTILOS_TABLA,
      startY: y,
      head: [['Métrica', 'Agrupado por', 'Filtros', 'Período']],
      body: metricas.map((m) => [m.nombre, m.agrupado, m.filtros, m.periodo]),
      margin: { left: 14, right: 14, bottom: 20 },
    });
  }

  pieInforme(doc, emitidoPor);
  doc.save(nombreArchivo(baseArchivo(respuesta.titulo)));
}
