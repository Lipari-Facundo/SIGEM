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
    <div style={S.field}>
      <label style={S.label} htmlFor={nombre}>{etiqueta}</label>
      <CampoPassword id={nombre} style={S.input} placeholder={placeholder} autoComplete={nombre === 'passwordActual' ? 'current-password' : 'new-password'}
        value={form[nombre]} onChange={cambiar(nombre)}
        className={errores[nombre] ? 'campo-invalido' : undefined} aria-invalid={Boolean(errores[nombre])} />
      {errores[nombre] && <small className="campo-error" role="alert">{errores[nombre]}</small>}
    </div>
  );

  return (
    <div style={S.page}>
      <div style={S.card}>
        <img src="/favicon1.svg" alt="SIGEM" style={{ width: '52px', height: '52px', display: 'block', margin: '0 auto 10px' }} />
        <h2 style={S.title}>Elegí tu contraseña</h2>
        <p style={S.texto}>
          Hola {user.nombre || user.username}: entraste con una contraseña temporal. Para continuar, elegí una propia
          (mínimo 8 caracteres, con una mayúscula, una minúscula y un número).
        </p>
        <form onSubmit={handleSubmit} style={S.form} noValidate>
          {campo('passwordActual', 'Contraseña temporal', 'La que recibiste por mail')}
          {campo('passwordNueva', 'Contraseña nueva', '••••••••')}
          {campo('confirmar', 'Repetir contraseña nueva', '••••••••')}
          {error && <div style={S.error} role="alert">{error}</div>}
          <button type="submit" style={S.btn} disabled={loading}>
            {loading ? 'Guardando...' : 'Guardar y continuar'}
          </button>
          <button type="button" style={S.link} onClick={() => { logout(); navigate('/login', { replace: true }); }}>
            Salir
          </button>
        </form>
      </div>
    </div>
  );
}

const S = {
  page: { minHeight: '100vh', background: 'linear-gradient(135deg, #0F2A2A 0%, #1B6B6B 100%)', display: 'flex', alignItems: 'center', justifyContent: 'center', fontFamily: "'Segoe UI', sans-serif", padding: '16px' },
  card: { background: '#fff', borderRadius: '16px', padding: '36px 32px', width: '100%', maxWidth: '440px', boxShadow: '0 20px 60px rgba(0,0,0,0.3)' },
  title: { textAlign: 'center', fontSize: '20px', fontWeight: '700', color: '#0F2A2A', margin: '0 0 10px' },
  texto: { color: '#555', fontSize: '13px', lineHeight: 1.5, margin: '0 0 20px', textAlign: 'center' },
  form: { display: 'flex', flexDirection: 'column', gap: '14px' },
  field: { display: 'flex', flexDirection: 'column', gap: '6px' },
  label: { fontSize: '13px', fontWeight: '600', color: '#333' },
  input: { padding: '12px 14px', borderRadius: '8px', border: '1.5px solid #ddd', fontSize: '14px', outline: 'none', background: '#fff', color: '#333' },
  error: { background: '#FFF3F3', color: '#D32F2F', padding: '10px 14px', borderRadius: '8px', fontSize: '13px', textAlign: 'center' },
  btn: { background: 'linear-gradient(135deg, #1B6B6B, #2A9090)', color: '#fff', border: 'none', borderRadius: '8px', padding: '13px', fontSize: '15px', fontWeight: '700', cursor: 'pointer', marginTop: '4px' },
  link: { background: 'none', border: 'none', color: '#1B6B6B', fontSize: '13px', cursor: 'pointer', textDecoration: 'underline' },
};
