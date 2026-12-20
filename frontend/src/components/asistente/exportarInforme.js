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

// Excel no acepta estos caracteres en el nombre de una hoja, y lo corta en 31.
const nombreHoja = (titulo, usados) => {
  const base = String(titulo || 'Tabla').replace(/[[\]:*?/\\]/g, ' ').trim().slice(0, 28) || 'Tabla';
  let nombre = base;
  for (let n = 2; usados.has(nombre.toLowerCase()); n++) nombre = `${base.slice(0, 26)} ${n}`;
  usados.add(nombre.toLowerCase());
  return nombre;
};

/**
 * HU-06: Excel con una hoja "Resumen" y una hoja por tabla. Las cifras van como números para que
 * se puedan sumar y filtrar. exceljs pesa: se carga recién cuando alguien descarga un Excel.
 */
export async function exportarExcel(respuesta, emitidoPor) {
  const { default: ExcelJS } = await import('exceljs');
  const libro = new ExcelJS.Workbook();
  libro.creator = 'SIGEM';
  libro.created = new Date();
  const usados = new Set(['resumen']);

  const resumen = libro.addWorksheet('Resumen');
  resumen.columns = [{ width: 22 }, { width: 90 }];
  const fila = (etiqueta, valor) => {
    const r = resumen.addRow([etiqueta, valor ?? '']);
    r.getCell(1).font = { bold: true };
    r.getCell(2).alignment = { wrapText: true, vertical: 'top' };
    r.getCell(1).alignment = { vertical: 'top' };
  };
  resumen.addRow(['SIGEM — Asistente IA']).font = { bold: true, size: 14 };
  resumen.addRow([]);
  fila('Informe', respuesta.titulo);
  fila('Período', respuesta.periodo);
  fila('Calculado', textoCalculadoEn(respuesta.calculadoEn));
  fila('Emitido por', emitidoPor);
  fila('Análisis (generado con IA)', respuesta.analisis);
  fila('Aviso', AVISO_INFORME);
  resumen.addRow([]);
  resumen.addRow(['Métricas usadas']).font = { bold: true };
  describirMetricas(respuesta.metricasUsadas).forEach((m) => {
    fila(m.nombre, `Agrupado por: ${m.agrupado} · Filtros: ${m.filtros} · Período: ${m.periodo}`);
  });

  (respuesta.secciones || []).forEach((seccion) => {
    const hoja = libro.addWorksheet(nombreHoja(seccion.titulo, usados));
    hoja.addRow([seccion.titulo]).font = { bold: true };
    const encabezado = hoja.addRow(seccion.columnas);
    encabezado.font = { bold: true };
    seccion.filas.forEach((f) => hoja.addRow(f));
    if (seccion.filas.length === 0) hoja.addRow(['Sin datos en el período.']);
    if (seccion.totales) hoja.addRow(seccion.totales).font = { bold: true };
    hoja.columns.forEach((columna, i) => { columna.width = i === 0 ? 28 : 16; });
    hoja.views = [{ state: 'frozen', ySplit: 2 }];
  });

  const contenido = await libro.xlsx.writeBuffer();
  const blob = new Blob([contenido], { type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet' });
  const enlace = document.createElement('a');
  enlace.href = URL.createObjectURL(blob);
  enlace.download = nombreArchivo(baseArchivo(respuesta.titulo), 'xlsx');
  document.body.appendChild(enlace);
  enlace.click();
  enlace.remove();
  setTimeout(() => URL.revokeObjectURL(enlace.href), 1000);
}
