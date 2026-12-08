import { isoLocal } from './fechas';

// Encabezado y pie comunes de los informes PDF de SIGEM (jsPDF + jspdf-autotable).

const VERDE_OSCURO = [15, 42, 42];
export const ESTILOS_TABLA = {
  headStyles: { fillColor: [27, 107, 107], textColor: 255, fontStyle: 'bold', fontSize: 9 },
  bodyStyles: { fontSize: 8, textColor: [40, 40, 40] },
  alternateRowStyles: { fillColor: [240, 247, 247] },
  styles: { overflow: 'linebreak', cellPadding: 2 },
};

// Logo de SIGEM (public/favicon.png, el mismo de la pestaña) como dataURL para jsPDF.
// Se precarga al importar el módulo; si todavía no cargó o falla, el encabezado sale sin logo.
let logoPng = null;
function precargarLogo() {
  if (typeof window === 'undefined' || typeof fetch === 'undefined') return;
  fetch('/favicon.png')
    .then((respuesta) => (respuesta.ok ? respuesta.blob() : Promise.reject(new Error('sin logo'))))
    .then((blob) => new Promise((resolver, rechazar) => {
      const lector = new FileReader();
      lector.onload = () => resolver(lector.result);
      lector.onerror = rechazar;
      lector.readAsDataURL(blob);
    }))
    .then((dataUrl) => { logoPng = dataUrl; })
    .catch(() => { logoPng = null; });
}
precargarLogo();

/**
 * Dibuja la banda superior con el título y devuelve la posición Y donde empieza el contenido.
 * `datos`: pares [etiqueta, valor] que se listan debajo (móvil, período, usuario, etc.).
 */
export function encabezadoInforme(doc, titulo, datos = []) {
  const ancho = doc.internal.pageSize.getWidth();
  doc.setFillColor(...VERDE_OSCURO);
  doc.rect(0, 0, ancho, 22, 'F');
  doc.setTextColor(255, 255, 255);
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(15);
  let xTexto = 14;
  if (logoPng) {
    try {
      doc.setFillColor(255, 255, 255);
      doc.roundedRect(9, 3, 16, 16, 2, 2, 'F');
      doc.addImage(logoPng, 'PNG', 10, 4, 14, 14);
      xTexto = 29;
    } catch {
      xTexto = 14;
    }
  }
  doc.text(`SIGEM — ${titulo}`, xTexto, 10);
  doc.setFont('helvetica', 'normal');
  doc.setFontSize(9);
  doc.text(`Generado: ${new Date().toLocaleString('es-AR', { dateStyle: 'short', timeStyle: 'short' })}`, xTexto, 17);

  let y = 29;
  doc.setTextColor(40, 40, 40);
  doc.setFontSize(10);
  datos.filter(([, valor]) => valor !== undefined && valor !== null && valor !== '').forEach(([etiqueta, valor]) => {
    doc.setFont('helvetica', 'bold');
    doc.text(`${etiqueta}:`, 14, y);
    doc.setFont('helvetica', 'normal');
    doc.text(String(valor), 14 + doc.getTextWidth(`${etiqueta}: `), y);
    y += 6;
  });
  return y + 2;
}

/** Título de sección; agrega página si no entra. Devuelve la nueva Y. */
export function tituloSeccion(doc, texto, y) {
  const alto = doc.internal.pageSize.getHeight();
  let posicion = y;
  if (posicion > alto - 40) {
    doc.addPage();
    posicion = 20;
  }
  doc.setFont('helvetica', 'bold');
  doc.setFontSize(11);
  doc.setTextColor(15, 42, 42);
  doc.text(texto, 14, posicion);
  doc.setFont('helvetica', 'normal');
  return posicion + 3;
}

/** Pie en todas las páginas, siempre al borde inferior (sirve para vertical y horizontal). */
export function pieInforme(doc, usuario) {
  const ancho = doc.internal.pageSize.getWidth();
  const alto = doc.internal.pageSize.getHeight();
  const total = doc.getNumberOfPages();
  for (let i = 1; i <= total; i++) {
    doc.setPage(i);
    doc.setDrawColor(210, 225, 225);
    doc.line(14, alto - 14, ancho - 14, alto - 14);
    doc.setFontSize(8);
    doc.setTextColor(120);
    doc.text(usuario ? `Emitido por: ${usuario}` : 'SIGEM', 14, alto - 8);
    doc.text(`Página ${i} de ${total}`, ancho - 14, alto - 8, { align: 'right' });
  }
}

/** Nombre de archivo con fecha local: SIGEM_<base>_AAAA-MM-DD.pdf */
export function nombreArchivo(base) {
  const limpio = String(base).replace(/[^A-Za-z0-9_-]+/g, '_');
  return `SIGEM_${limpio}_${isoLocal(new Date())}.pdf`;
}
