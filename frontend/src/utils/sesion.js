/** Clave del tema elegido: es del dispositivo, no de la sesión, y sobrevive al cierre de sesión. */
export const CLAVE_TEMA = 'sigem.tema';

/** Borra los datos de la sesión (token, usuario) y conserva la preferencia de tema. */
export function limpiarSesion() {
  const tema = localStorage.getItem(CLAVE_TEMA);
  localStorage.clear();
  if (tema) localStorage.setItem(CLAVE_TEMA, tema);
}
