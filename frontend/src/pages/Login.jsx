import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { authService, guardiaService } from '../services/api';
import CampoPassword from '../components/ui/CampoPassword';
import { useAuth } from '../context/AuthContext';
import './Auth.css';

export default function Login() {
  const [form, setForm] = useState({ username: '', password: '' });
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  // "¿Olvidaste tu contraseña?": pide el enlace de recuperación por mail
  const [recuperando, setRecuperando] = useState(false);
  const [usuarioOEmail, setUsuarioOEmail] = useState('');
  const [avisoRecuperacion, setAvisoRecuperacion] = useState('');
  const { login } = useAuth();

  const pedirRecuperacion = async (e) => {
    e.preventDefault();
    setError('');
    setAvisoRecuperacion('');
    if (!usuarioOEmail.trim()) {
      setError('Ingresá tu usuario o email.');
      return;
    }
    setLoading(true);
    try {
      const { data } = await authService.recuperarPassword({ usuarioOEmail: usuarioOEmail.trim() });
      setAvisoRecuperacion(data?.message || 'Si el usuario existe, te enviamos un enlace por mail.');
    } catch (err) {
      setError(err?.response?.data?.message || 'No se pudo procesar el pedido. Intentá nuevamente.');
    } finally {
      setLoading(false);
    }
  };
  const navigate = useNavigate();

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const res = await authService.login({ username: form.username, password: form.password });
      const data = res.data;
      login({ username: data.username, nombre: data.nombre, apellido: data.apellido, rol: data.rol, activo: data.activo, fotoPerfil: data.fotoPerfil, debeCambiarPassword: Boolean(data.debeCambiarPassword) }, data.token);
      if (data.debeCambiarPassword) {
        navigate('/cambiar-password');
        return;
      }
      // El Despachador empieza por su guardia: sin ella no puede registrar incidentes
      if (data.rol === 'DES') {
        const conGuardia = await guardiaService.listar()
          .then(({ data: mias }) => (Array.isArray(mias) ? mias : []).some(g => g.estado === 'ACTIVA' && g.tipoGuardia === 'DESPACHO'))
          .catch(() => true);
        navigate(conGuardia ? '/dashboard' : '/guardias');
        return;
      }
      navigate('/dashboard');
    } catch (err) {
      const message = err?.response?.status === 401
        ? 'Usuario o contraseña incorrectos'
        : err?.response?.data?.message || err?.response?.data?.error || 'No se pudo iniciar sesión. Intentá nuevamente.';
      setError(message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-page">
      <div className="auth-card">
        <div className="auth-marca">
          <img src="/favicon.png" alt="" className="auth-logo" />
          <div className="auth-nombre">SIGE<span>M</span></div>
          <p className="auth-sub">Sistema Integral de Gestión de Emergencias Médicas</p>
        </div>

        {recuperando ? (
          <>
            <h2 className="auth-titulo">Recuperar contraseña</h2>
            <form onSubmit={pedirRecuperacion} className="auth-form" noValidate>
              <p className="auth-texto">Ingresá tu usuario o el email registrado. Te enviaremos un enlace para elegir una contraseña nueva (vence en 30 minutos).</p>
              <div className="ui-field">
                <label className="ui-field__label" htmlFor="login-recuperar">Usuario o email</label>
                <input id="login-recuperar" className="ui-input" type="text" autoComplete="username"
                  value={usuarioOEmail} onChange={e => setUsuarioOEmail(e.target.value)} />
              </div>
              {error && <div className="ui-alert ui-alert--danger" role="alert">{error}</div>}
              {avisoRecuperacion && <div className="ui-alert ui-alert--success" role="status">{avisoRecuperacion}</div>}
              <button type="submit" className="ui-btn ui-btn--primary ui-btn--lg ui-btn--block" disabled={loading}>
                {loading ? 'Enviando...' : 'Enviar enlace'}
              </button>
              <button type="button" className="auth-link" onClick={() => { setRecuperando(false); setError(''); setAvisoRecuperacion(''); }}>
                ← Volver al inicio de sesión
              </button>
            </form>
          </>
        ) : (
          <>
            <h2 className="auth-titulo">Iniciar sesión</h2>

            <form onSubmit={handleSubmit} className="auth-form">
              <div className="ui-field">
                <label className="ui-field__label" htmlFor="login-usuario">Usuario</label>
                <input id="login-usuario" className="ui-input" type="text" placeholder="Ingresá tu usuario" autoComplete="username"
                  value={form.username} onChange={e => setForm({ ...form, username: e.target.value })} required />
              </div>

              <div className="ui-field">
                <label className="ui-field__label" htmlFor="login-password">Contraseña</label>
                <CampoPassword id="login-password" placeholder="••••••••" autoComplete="current-password"
                  value={form.password} onChange={e => setForm({ ...form, password: e.target.value })} required />
              </div>

              {error && <div className="ui-alert ui-alert--danger" role="alert">{error}</div>}

              <button type="submit" className="ui-btn ui-btn--primary ui-btn--lg ui-btn--block" disabled={loading}>
                {loading ? 'Verificando...' : 'Ingresar'}
              </button>
              <button type="button" className="auth-link"
                onClick={() => { setRecuperando(true); setError(''); setUsuarioOEmail(form.username); }}>
                ¿Olvidaste tu contraseña?
              </button>
            </form>
          </>
        )}

        <p className="auth-pie">Acceso seguro · SIGEM Córdoba</p>
      </div>
    </div>
  );
}
