/**
 * Tablas que en celular se muestran como tarjetas (una por fila).
 * Basta con poner className="tabla-apilable" en el <table>: este observador copia el
 * título de cada columna (<th>) al atributo data-label de sus celdas, y el CSS de
 * components/ui/ui.css lo muestra como etiqueta por debajo de 640 px.
 */
const SELECTOR = 'table.tabla-apilable';

function etiquetar(tabla) {
  const titulos = [...tabla.querySelectorAll(':scope > thead > tr:last-child > th')]
    .map((th) => th.textContent.trim());
  if (!titulos.length) return;
  tabla.querySelectorAll(':scope > tbody > tr').forEach((fila) => {
    let columna = 0;
    [...fila.children].forEach((celda) => {
      const span = Number(celda.getAttribute('colspan')) || 1;
      const etiqueta = span === 1 ? (titulos[columna] || '') : '';
      if (celda.getAttribute('data-label') !== etiqueta) celda.setAttribute('data-label', etiqueta);
      columna += span;
    });
  });
}

export function iniciarTablasApilables() {
  if (typeof window === 'undefined' || !('MutationObserver' in window)) return;
  let pendiente = false;
  const recorrer = () => {
    pendiente = false;
    document.querySelectorAll(SELECTOR).forEach(etiquetar);
  };
  const programar = () => {
    if (pendiente) return;
    pendiente = true;
    requestAnimationFrame(recorrer);
  };
  // Solo cambios de estructura (filas nuevas, re-render): setAttribute no vuelve a disparar
  new MutationObserver(programar).observe(document.body, { childList: true, subtree: true });
  programar();
}
