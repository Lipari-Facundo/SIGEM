import { createContext, useContext, useEffect, useState } from 'react';
import { limpiarSesion } from '../utils/sesion';

const AuthContext = createContext(null);

// Aviso que sobrevive a la recarga de la pestaña (solo en esta pestaña).
const CLAVE_AVISO_SESION = 'sigem.avisoSesion';

const leerUsuarioGuardado = () => {
  try {
    return JSON.parse(localStorage.getItem('user') || 'null');
  } catch {
    return null;
  }
};

const etiquetaRol = { ENF: 'Enfermero', JEF: 'Coordinación de Enfermería', DES: 'Despachador', ADM: 'Administrador', DIR: 'Directivo' };

export function AuthProvider({ children }) {
  const [user, setUser] = useState(leerUsuarioGuardado);
  const [avisoSesion, setAvisoSesion] = useState(() => sessionStorage.getItem(CLAVE_AVISO_SESION) || '');

  // El token y el usuario se comparten entre las pestañas del mismo navegador. Si otra pestaña
  // inicia sesión con otra cuenta o la cierra, esta pestaña no puede seguir mostrando el rol
  // anterior con el token nuevo: avisa y se recarga con la sesión vigente (o vuelve al login).
  useEffect(() => {
    const alCambiarOtraPestana = (event) => {
      if (event.key !== null && event.key !== 'token' && event.key !== 'user') return;
      const actual = user;
      const nuevo = leerUsuarioGuardado();
      if (!actual && !nuevo) return;
      if (actual && nuevo && actual.username === nuevo.username && actual.rol === nuevo.rol) {
        setUser(nuevo);
        return;
      }
      if (!nuevo) {
        sessionStorage.setItem(CLAVE_AVISO_SESION, 'Se cerró la sesión desde otra pestaña de este navegador.');
        window.location.assign('/login');
        return;
      }
      const nombre = `${nuevo.nombre || ''} ${nuevo.apellido || ''}`.trim() || nuevo.username;
      sessionStorage.setItem(CLAVE_AVISO_SESION,
        `Se inició otra sesión en este navegador (${nombre}, ${etiquetaRol[nuevo.rol] || nuevo.rol}). `
        + 'Esta pestaña pasó a esa sesión. Para usar dos roles a la vez, abrí el otro en una ventana de incógnito o en otro navegador.');
      window.location.assign(nuevo.debeCambiarPassword ? '/cambiar-password' : '/dashboard');
    };
    window.addEventListener('storage', alCambiarOtraPestana);
    return () => window.removeEventListener('storage', alCambiarOtraPestana);
  }, [user]);

  const cerrarAviso = () => {
    sessionStorage.removeItem(CLAVE_AVISO_SESION);
    setAvisoSesion('');
  };

  const login = (userData, token) => {
    cerrarAviso();
    localStorage.setItem('token', token);
    localStorage.setItem('user', JSON.stringify(userData));
    setUser(userData);
  };

  const updateUser = (updatedData) => {
    const nextUser = { ...user, ...updatedData };
    localStorage.setItem('user', JSON.stringify(nextUser));
    setUser(nextUser);
  };

  const logout = () => {
    limpiarSesion();
    setUser(null);
  };

  return (
    <AuthContext.Provider value={{ user, login, updateUser, logout }}>
      {avisoSesion && (
        <div className="ui-alert ui-alert--warning aviso-sesion" role="status">
          <span>{avisoSesion}</span>
          <button type="button" className="aviso-sesion__cerrar" onClick={cerrarAviso} aria-label="Cerrar aviso">×</button>
        </div>
      )}
      {children}
    </AuthContext.Provider>
  );
}

export const useAuth = () => useContext(AuthContext);
