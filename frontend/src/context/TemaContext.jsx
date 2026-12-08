import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { CLAVE_TEMA as CLAVE } from '../utils/sesion';
const TemaContext = createContext(null);
const consultaOscuro = () => window.matchMedia?.('(prefers-color-scheme: dark)');

function leerPreferencia() {
  try {
    const guardada = localStorage.getItem(CLAVE);
    return guardada === 'claro' || guardada === 'oscuro' ? guardada : 'sistema';
  } catch {
    return 'sistema';
  }
}

/**
 * Tema claro/oscuro. Sin elección guardada sigue al sistema operativo (y lo escucha si cambia).
 * Elegir el mismo tema que el sistema borra la elección: vuelve a seguir al sistema.
 * Aplica `data-theme="dark"` en <html>; los colores salen de styles/tokens.css.
 */
export function TemaProvider({ children }) {
  const [preferencia, setPreferencia] = useState(leerPreferencia);
  const [sistemaOscuro, setSistemaOscuro] = useState(() => Boolean(consultaOscuro()?.matches));

  useEffect(() => {
    const consulta = consultaOscuro();
    if (!consulta) return undefined;
    const alCambiar = (evento) => setSistemaOscuro(evento.matches);
    // Safari < 14 solo tiene addListener/removeListener
    if (consulta.addEventListener) {
      consulta.addEventListener('change', alCambiar);
      return () => consulta.removeEventListener('change', alCambiar);
    }
    consulta.addListener(alCambiar);
    return () => consulta.removeListener(alCambiar);
  }, []);

  const tema = preferencia === 'sistema' ? (sistemaOscuro ? 'oscuro' : 'claro') : preferencia;

  useEffect(() => {
    const raiz = document.documentElement;
    if (tema === 'oscuro') raiz.dataset.theme = 'dark';
    else delete raiz.dataset.theme;
  }, [tema]);

  const alternarTema = useCallback(() => {
    const siguiente = tema === 'oscuro' ? 'claro' : 'oscuro';
    const igualAlSistema = siguiente === (sistemaOscuro ? 'oscuro' : 'claro');
    setPreferencia(igualAlSistema ? 'sistema' : siguiente);
    try {
      if (igualAlSistema) localStorage.removeItem(CLAVE);
      else localStorage.setItem(CLAVE, siguiente);
    } catch { /* modo privado: solo para esta sesión */ }
  }, [tema, sistemaOscuro]);

  const valor = useMemo(() => ({ tema, preferencia, alternarTema }), [tema, preferencia, alternarTema]);
  return <TemaContext.Provider value={valor}>{children}</TemaContext.Provider>;
}

export function useTema() {
  const contexto = useContext(TemaContext);
  if (!contexto) throw new Error('useTema debe usarse dentro de TemaProvider');
  return contexto;
}
