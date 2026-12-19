import { isoLocal } from './fechas';
import { CHART, colorDe } from './chartColors';
import { bloquesDeTexto, textoParaPdf } from './textoIa';

// Encabezado y pie comunes de los informes PDF de SIGEM (jsPDF + jspdf-autotable).

const VERDE_OSCURO = [15, 42, 42];
export const ESTILOS_TABLA = {
  headStyles: { fillColor: [27, 107, 107], textColor: 255, fontStyle: 'bold', fontSize: 9 },
  bodyStyles: { fontSize: 8, textColor: [40, 40, 40] },
  alternateRowStyles: { fillColor: [240, 247, 247] },
  styles: { overflow: 'linebreak', cellPadding: 2 },
};

// Franja de colores de la paleta (encabezado y pie de todos los informes)
const FRANJA = [[15, 79, 85], [27, 107, 107], [58, 156, 143], [31, 125, 67], [22, 106, 171], [150, 90, 0]];

const hexARgb = (hex) => {
  const h = String(hex).replace('#', '');
  return [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16));
};

/** Dibuja la franja de colores a lo ancho de la página, en la altura `y`. */
export function franjaColores(doc, y, alto = 1.6) {
  const ancho = doc.internal.pageSize.getWidth();
  const tramo = ancho / FRANJA.length;
  FRANJA.forEach((color, i) => {
    doc.setFillColor(...color);
    doc.rect(i * tramo, y, tramo + 0.2, alto, 'F');
  });
}

// Logo de SIGEM (public/favicon.png, el mismo de la pestaña) como dataURL para jsPDF.
// Se precarga al importar el módulo; si todavía no cargó o falla, el encabezado sale sin logo.
let logoPng = null;
const LADO_LOGO = 160;
function precargarLogo() {
  if (typeof window === 'undefined' || typeof fetch === 'undefined') return;
  fetch('/favicon.png')
    .then((respuesta) => (respuesta.ok ? respuesta.blob() : Promise.reject(new Error('sin logo'))))
    .then((blob) => createImageBitmap(blob))
    .then((imagen) => {
      // El favicon es de 1254 px: incrustado tal cual, cada PDF pesaba ~6 MB. En el encabezado
      // ocupa 14 mm, así que con LADO_LOGO px alcanza para que se vea nítido al imprimir.
      const lienzo = document.createElement('canvas');
      lienzo.width = LADO_LOGO;
      lienzo.height = LADO_LOGO;
      lienzo.getContext('2d').drawImage(imagen, 0, 0, LADO_LOGO, LADO_LOGO);
      imagen.close?.();
      logoPng = lienzo.toDataURL('image/png');
    })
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
  franjaColores(doc, 22);

  let y = 31;
  doc.setTextColor(40, 40, 40);
  doc.setFontSize(10);
  datos.filter(([, valor]) => valor !== undefined && valor !== null && valor !== '').forEach(([etiqueta, valor]) => {
    doc.setFont('helvetica', 'bold');
    doc.text(`${etiqueta}:`, 14, y);
    // jsPDF no mide el espacio final: se suma un margen fijo después de los dos puntos
    const anchoEtiqueta = doc.getTextWidth(`${etiqueta}:`) + 1.8;
    doc.setFont('helvetica', 'normal');
    doc.text(String(valor), 14 + anchoEtiqueta, y);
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
    franjaColores(doc, alto - 14, 1.2);
    doc.setFontSize(8);
    doc.setTextColor(120);
    doc.text(usuario ? `SIGEM · Emitido por: ${usuario}` : 'SIGEM — Sistema Integral de Gestión de Emergencias Médicas', 14, alto - 8);
    doc.text(`Página ${i} de ${total}`, ancho - 14, alto - 8, { align: 'right' });
  }
}

/** Nombre de archivo con fecha local: SIGEM_<base>_AAAA-MM-DD.pdf (o la extensión indicada). */
export function nombreArchivo(base, extension = 'pdf') {
  // Sin tildes (Enfermería → Enfermeria) antes de reemplazar lo que no sea ASCII
  const limpio = String(base).normalize('NFD').replace(/\p{M}/gu, '').replace(/[^A-Za-z0-9_-]+/g, '_');
  return `SIGEM_${limpio}_${isoLocal(new Date())}.${extension}`;
}

/** Agrega página si el bloque de `alto` mm no entra; devuelve la Y donde dibujar. */
function lugarPara(doc, y, alto) {
  if (y + alto > doc.internal.pageSize.getHeight() - 22) {
    doc.addPage();
    return 20;
  }
  return y;
}

const recortar = (doc, texto, maximo) => {
  let t = String(texto ?? '');
  if (doc.getTextWidth(t) <= maximo) return t;
  while (t.length > 1 && doc.getTextWidth(`${t}…`) > maximo) t = t.slice(0, -1);
  return `${t}…`;
};

/**
 * Gráfico de barras horizontales dibujado con jsPDF (vectorial, con la paleta).
 * `datos`: [{ etiqueta, valor, clave? }]. Con `porEstado`, cada barra usa el color de su estado.
 * Devuelve la Y siguiente.
 */
export function graficoBarras(doc, y, titulo, datos, { porEstado = false, vacio = 'Sin datos en el período' } = {}) {
  const filas = (datos || []).filter((d) => Number(d.valor) > 0);
  const altoFila = 6.5;
  const alto = 10 + Math.max(filas.length, 1) * altoFila;
  let posicion = lugarPara(doc, y, alto);
  posicion = tituloSeccion(doc, titulo, posicion) + 3;
  const ancho = doc.internal.pageSize.getWidth();
  const anchoEtiqueta = 52;
  const inicioBarra = 14 + anchoEtiqueta + 2;
  const anchoBarras = ancho - 14 - inicioBarra - 14;
  doc.setFontSize(8);
  if (!filas.length) {
    doc.setTextColor(120);
    doc.text(vacio, 14, posicion + 4);
    return posicion + 12;
  }
  const maximo = Math.max(...filas.map((d) => Number(d.valor)));
  filas.forEach((d, i) => {
    const yFila = posicion + i * altoFila;
    doc.setTextColor(...hexARgb(CHART.texto));
    doc.text(recortar(doc, d.etiqueta, anchoEtiqueta), 14, yFila + 4);
    doc.setFillColor(...hexARgb(CHART.grilla));
    doc.rect(inicioBarra, yFila + 0.8, anchoBarras, 4.2, 'F');
    doc.setFillColor(...hexARgb(colorDe(porEstado ? d.clave : undefined, i))); // un color por categoría, igual que en pantalla
    doc.rect(inicioBarra, yFila + 0.8, Math.max(0.8, (Number(d.valor) / maximo) * anchoBarras), 4.2, 'F');
    doc.setTextColor(...hexARgb(CHART.texto));
    doc.text(String(d.valor), ancho - 14, yFila + 4, { align: 'right' });
  });
  return posicion + filas.length * altoFila + 8;
}

/** Gráfico de columnas para series en el tiempo (`datos`: [{ etiqueta, valor }]). Devuelve la Y siguiente. */
export function graficoColumnas(doc, y, titulo, datos) {
  const alto = 58;
  let posicion = lugarPara(doc, y, alto);
  posicion = tituloSeccion(doc, titulo, posicion) + 3;
  const ancho = doc.internal.pageSize.getWidth();
  const izquierda = 22;
  const anchoArea = ancho - 14 - izquierda;
  const altoArea = 38;
  const base = posicion + altoArea;
  doc.setFontSize(7);
  if (!datos?.length) {
    doc.setTextColor(120);
    doc.setFontSize(8);
    doc.text('Sin datos en el período', 14, posicion + 4);
    return posicion + 12;
  }
  const maximo = Math.max(1, ...datos.map((d) => Number(d.valor) || 0));
  // Grilla con tres marcas (0, mitad y máximo) y el eje
  doc.setDrawColor(...hexARgb(CHART.grilla));
  doc.setTextColor(...hexARgb(CHART.eje));
  [0, Math.round(maximo / 2), maximo].filter((v, i, arr) => arr.indexOf(v) === i).forEach((v) => {
    const yMarca = base - (v / maximo) * altoArea;
    doc.line(izquierda, yMarca, ancho - 14, yMarca);
    doc.text(String(v), izquierda - 2, yMarca + 1, { align: 'right' });
  });
  const paso = anchoArea / datos.length;
  const anchoColumna = Math.min(10, paso * 0.7);
  const cadaCuantas = Math.ceil(datos.length / 12);
  datos.forEach((d, i) => {
    const altoColumna = ((Number(d.valor) || 0) / maximo) * altoArea;
    const x = izquierda + i * paso + (paso - anchoColumna) / 2;
    // El color se fija en cada columna: doc.text() pisa el color de relleno
    doc.setFillColor(...hexARgb(CHART.primario));
    if (altoColumna > 0) doc.rect(x, base - altoColumna, anchoColumna, altoColumna, 'F');
    if (i % cadaCuantas === 0) doc.text(recortar(doc, d.etiqueta, paso * cadaCuantas - 1), x + anchoColumna / 2, base + 4, { align: 'center' });
  });
  return base + 12;
}

/**
 * Texto del resumen con IA ("## títulos", "- viñetas", párrafos) con salto de página.
 * Devuelve la posición siguiente.
 */
export function bloqueTextoIa(doc, y, titulo, texto, nota) {
  const ancho = doc.internal.pageSize.getWidth() - 28;
  let posicion = tituloSeccion(doc, titulo, y) + 3;
  const ajustar = (contenido, anchoMaximo) => doc.splitTextToSize(textoParaPdf(contenido), anchoMaximo);
  const escribir = (lineas, x, alto = 4.6) => {
    lineas.forEach((linea) => {
      posicion = lugarPara(doc, posicion, alto);
      doc.text(linea, x, posicion);
      posicion += alto;
    });
  };
  bloquesDeTexto(texto).forEach((bloque) => {
    doc.setTextColor(...hexARgb(CHART.texto));
    if (bloque.tipo === 'titulo') {
      posicion = lugarPara(doc, posicion + 1.5, 10);
      doc.setFont('helvetica', 'bold');
      doc.setFontSize(10);
      escribir(ajustar(bloque.texto, ancho), 14, 5.2);
    } else if (bloque.tipo === 'lista') {
      doc.setFont('helvetica', 'normal');
      doc.setFontSize(9.5);
      bloque.items.forEach((item) => {
        const lineas = ajustar(item, ancho - 6);
        posicion = lugarPara(doc, posicion, 4.6);
        doc.text('•', 16, posicion);
        escribir(lineas, 20);
      });
    } else {
      doc.setFont('helvetica', 'normal');
      doc.setFontSize(9.5);
      escribir(ajustar(bloque.texto, ancho), 14);
    }
  });
  if (nota) {
    doc.setFont('helvetica', 'italic');
    doc.setFontSize(8);
    doc.setTextColor(...hexARgb(CHART.eje));
    escribir(ajustar(nota, ancho), 14, 4);
  }
  doc.setFont('helvetica', 'normal');
  return posicion + 6;
}
