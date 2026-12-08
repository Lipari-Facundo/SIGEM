import { useState } from 'react';
import { Navigate, useNavigate } from 'react-router-dom';
import { authService } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { reglas, validar, hayErrores } from '../utils/validaciones';
import CampoPassword from '../components/ui/CampoPassword';

const ESQUEMA = {
  passwordActual: [reglas.requerido('Ingresá la contraseña temporal que recibiste por mail.')],
  passwordNueva: [reglas.requerido('Ingresá la contraseña nueva.'), reglas.passwordSegura,
    (valor, todos) => (valor && valor === todos.passwordActual ? 'Tiene que ser distinta de la temporal.' : '')],
  confirmar: [reglas.requerido('Repetí la contraseña nueva.'),
    (valor, todos) => (valor && valor !== todos.passwordNueva ? 'Las contraseñas no coinciden.' : '')],
};

/** Primer ingreso: el usuario entra con la contraseña temporal del mail y debe elegir una propia. */
export default function CambiarPassword() {
  const { user, login, logout } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ passwordActual: '', passwordNueva: '', confirmar: '' });
  const [errores, setErrores] = useState({});
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  if (!user) return <Navigate to="/login" replace />;
  if (!user.debeCambiarPassword) return <Navigate to="/dashboard" replace />;

  const cambiar = (campo) => (e) => setForm({ ...form, [campo]: e.target.value });

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    const nuevos = validar(form, ESQUEMA);
    setErrores(nuevos);
    if (hayErrores(nuevos)) return;
    setLoading(true);
    try {
      await authService.cambiarPassword({ passwordActual: form.passwordActual, passwordNueva: form.passwordNueva });
      login({ ...user, debeCambiarPassword: false }, localStorage.getItem('token'));
      navigate('/dashboard', { replace: true });
    } catch (err) {
      setError(err?.response?.data?.message || 'No se pudo cambiar la contraseña. Intentá nuevamente.');
    } finally {
      setLoading(false);
    }
  };

  const campo = (nombre, etiqueta, placeholder) => (
    <div className="ui-field">
      <label className="ui-field__label" htmlFor={nombre}>{etiqueta}</label>
      <CampoPassword id={nombre} placeholder={placeholder} autoComplete={nombre === 'passwordActual' ? 'current-password' : 'new-password'}
        value={form[nombre]} onChange={cambiar(nombre)}
        className={errores[nombre] ? 'campo-invalido' : undefined} aria-invalid={Boolean(errores[nombre])} />
      {errores[nombre] && <small className="campo-error" role="alert">{errores[nombre]}</small>}
    </div>
  );

  return (
    <div className="auth-page">
      <div className="auth-card">
        <img src="/favicon.png" alt="SIGEM" className="auth-logo" />
        <h2 className="auth-titulo">Elegí tu contraseña</h2>
        <p className="auth-texto">
          Hola {user.nombre || user.username}: entraste con una contraseña temporal. Para continuar, elegí una propia
          (mínimo 8 caracteres, con una mayúscula, una minúscula y un número).
        </p>
        <form onSubmit={handleSubmit} className="auth-form" noValidate>
          {campo('passwordActual', 'Contraseña temporal', 'La que recibiste por mail')}
          {campo('passwordNueva', 'Contraseña nueva', '••••••••')}
          {campo('confirmar', 'Repetir contraseña nueva', '••••••••')}
          {error && <div className="ui-alert ui-alert--danger" role="alert">{error}</div>}
          <button type="submit" className="ui-btn ui-btn--primary ui-btn--lg ui-btn--block" disabled={loading}>
            {loading ? 'Guardando...' : 'Guardar y continuar'}
          </button>
          <button type="button" className="auth-link" onClick={() => { logout(); navigate('/login', { replace: true }); }}>
            Salir
          </button>
        </form>
      </div>
    </div>
  );
}
