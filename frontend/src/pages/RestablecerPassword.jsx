import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { authService } from '../services/api';
import { reglas, validar, hayErrores } from '../utils/validaciones';
import CampoPassword from '../components/ui/CampoPassword';

const ESQUEMA = {
  passwordNueva: [reglas.requerido('Ingresá la contraseña nueva.'), reglas.passwordSegura],
  confirmar: [reglas.requerido('Repetí la contraseña nueva.'),
    (valor, todos) => (valor && valor !== todos.passwordNueva ? 'Las contraseñas no coinciden.' : '')],
};

/** Página pública a la que lleva el enlace del mail de recuperación (?token=...). */
export default function RestablecerPassword() {
  const [params] = useSearchParams();
  const token = params.get('token') || '';
  const [form, setForm] = useState({ passwordNueva: '', confirmar: '' });
  const [errores, setErrores] = useState({});
  const [error, setError] = useState('');
  const [listo, setListo] = useState('');
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    const nuevos = validar(form, ESQUEMA);
    setErrores(nuevos);
    if (hayErrores(nuevos)) return;
    setLoading(true);
    try {
      const { data } = await authService.restablecerPassword({ token, passwordNueva: form.passwordNueva });
      setListo(data?.message || 'Listo: ya podés ingresar con tu contraseña nueva.');
    } catch (err) {
      setError(err?.response?.data?.message || 'No se pudo restablecer la contraseña. Pedí un enlace nuevo.');
    } finally {
      setLoading(false);
    }
  };

  const campo = (nombre, etiqueta) => (
    <div className="ui-field">
      <label className="ui-field__label" htmlFor={nombre}>{etiqueta}</label>
      <CampoPassword id={nombre} placeholder="••••••••" autoComplete="new-password"
        value={form[nombre]} onChange={(e) => setForm({ ...form, [nombre]: e.target.value })}
        className={errores[nombre] ? 'campo-invalido' : undefined} aria-invalid={Boolean(errores[nombre])} />
      {errores[nombre] && <small className="campo-error" role="alert">{errores[nombre]}</small>}
    </div>
  );

  return (
    <div className="auth-page">
      <div className="auth-card">
        <img src="/favicon.png" alt="SIGEM" className="auth-logo" />
        <h2 className="auth-titulo">Restablecer contraseña</h2>
        {!token ? (
          <div className="ui-alert ui-alert--danger" role="alert">El enlace no es válido. Pedí uno nuevo desde el inicio de sesión.</div>
        ) : listo ? (
          <div className="ui-alert ui-alert--success" role="status">{listo}</div>
        ) : (
          <form onSubmit={handleSubmit} className="auth-form" noValidate>
            <p className="auth-texto">Elegí una contraseña nueva: mínimo 8 caracteres, con una mayúscula, una minúscula y un número.</p>
            {campo('passwordNueva', 'Contraseña nueva')}
            {campo('confirmar', 'Repetir contraseña nueva')}
            {error && <div className="ui-alert ui-alert--danger" role="alert">{error}</div>}
            <button type="submit" className="ui-btn ui-btn--primary ui-btn--lg ui-btn--block" disabled={loading}>
              {loading ? 'Guardando...' : 'Guardar contraseña'}
            </button>
          </form>
        )}
        <Link to="/login" className="auth-link">← Ir al inicio de sesión</Link>
      </div>
    </div>
  );
}
