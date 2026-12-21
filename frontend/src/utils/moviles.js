// Etiqueta "Base Central - M-01" para identificar un móvil por su base y número interno.
export function etiquetaBaseMovil(movil) {
  if (!movil) return '—';
  const base = (movil.baseOperativa || '').trim();
  const interno = (movil.numeroInterno || '').trim();
  if (base && interno) return `${base} - ${interno}`;
  return base || interno || '—';
}

// Ordena por base operativa y, dentro de cada base, por número interno.
export function compararPorBaseMovil(a, b) {
  return etiquetaBaseMovil(a).localeCompare(etiquetaBaseMovil(b), 'es', { numeric: true, sensitivity: 'base' });
}
