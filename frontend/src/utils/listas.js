/** Devuelve el valor si es un array y, si no (null, undefined, objeto de error), una lista vacía. */
export function comoLista(valor) {
  return Array.isArray(valor) ? valor : [];
}
