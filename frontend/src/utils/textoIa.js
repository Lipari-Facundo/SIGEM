/**
 * El resumen de IA llega como texto con "## Título" y viñetas "- ". Lo pasamos a bloques
 * para mostrarlo en pantalla y en el PDF sin interpretar HTML ni markdown completo.
 */
export function bloquesDeTexto(texto) {
  const bloques = [];
  String(texto || '').split(/\r?\n/).forEach((linea) => {
    const limpia = linea.trim();
    if (!limpia) return;
    const titulo = limpia.match(/^#{1,6}\s+(.*)$/);
    if (titulo) { bloques.push({ tipo: 'titulo', texto: sinMarcas(titulo[1]) }); return; }
    const vineta = limpia.match(/^[-*•]\s+(.*)$/);
    if (vineta) {
      const anterior = bloques[bloques.length - 1];
      if (anterior?.tipo === 'lista') anterior.items.push(sinMarcas(vineta[1]));
      else bloques.push({ tipo: 'lista', items: [sinMarcas(vineta[1])] });
      return;
    }
    bloques.push({ tipo: 'parrafo', texto: sinMarcas(limpia) });
  });
  return bloques;
}

// Negritas y cursivas de markdown: se muestran como texto plano
const sinMarcas = (texto) => texto.replace(/\*\*(.+?)\*\*/g, '$1').replace(/__(.+?)__/g, '$1');
