import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { authService } from '../services/api';
import CampoPassword from '../components/ui/CampoPassword';
import { useAuth } from '../context/AuthContext';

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
      navigate(data.debeCambiarPassword ? '/cambiar-password' : '/dashboard');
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
    <div style={S.page}>
      <div style={S.card}>
        <div style={S.header}>
          <img src="/favicon1.svg" alt="" style={S.logo} />
          <div style={S.logoText}>
            <span style={{ color: '#1B6B6B' }}>SIGE</span>
            <span style={{ color: '#4CAF50' }}>M</span>
          </div>
          <p style={S.logoSub}>Sistema Integral de Gestión de Emergencias Médicas</p>
        </div>

        {recuperando ? (
          <>
            <h2 style={S.title}>Recuperar contraseña</h2>
            <form onSubmit={pedirRecuperacion} style={S.form} noValidate>
              <p style={S.ayuda}>Ingresá tu usuario o el email registrado. Te enviaremos un enlace para elegir una contraseña nueva (vence en 30 minutos).</p>
              <div style={S.field}>
                <label style={S.label} htmlFor="login-recuperar">Usuario o email</label>
                <input id="login-recuperar" style={S.input} type="text" autoComplete="username"
                  value={usuarioOEmail} onChange={e => setUsuarioOEmail(e.target.value)} />
              </div>
              {error && <div style={S.error} role="alert">{error}</div>}
              {avisoRecuperacion && <div style={S.ok} role="status">{avisoRecuperacion}</div>}
              <button type="submit" style={S.btn} disabled={loading}>
                {loading ? 'Enviando...' : 'Enviar enlace'}
              </button>
              <button type="button" style={S.link} onClick={() => { setRecuperando(false); setError(''); setAvisoRecuperacion(''); }}>
                ← Volver al inicio de sesión
              </button>
            </form>
          </>
        ) : (
          <>
            <h2 style={S.title}>Iniciar Sesión</h2>

            <form onSubmit={handleSubmit} style={S.form}>
              <div style={S.field}>
                <label style={S.label} htmlFor="login-usuario">Usuario</label>
                <input id="login-usuario" style={S.input} type="text" placeholder="Ingresá tu usuario" autoComplete="username"
                  value={form.username} onChange={e => setForm({ ...form, username: e.target.value })} required />
              </div>

              <div style={S.field}>
                <label style={S.label} htmlFor="login-password">Contraseña</label>
                <CampoPassword id="login-password" style={S.input} placeholder="••••••••" autoComplete="current-password"
                  value={form.password} onChange={e => setForm({ ...form, password: e.target.value })} required />
              </div>

              {error && <div style={S.error} role="alert">{error}</div>}

              <button type="submit" style={S.btn} disabled={loading}>
                {loading ? 'Verificando...' : 'Ingresar al Sistema'}
              </button>
              <button type="button" style={S.link}
                onClick={() => { setRecuperando(true); setError(''); setUsuarioOEmail(form.username); }}>
                ¿Olvidaste tu contraseña?
              </button>
            </form>
          </>
        )}

        <p style={S.footer}>🔒 Acceso seguro — SIGEM Córdoba</p>
      </div>
    </div>
  );
}

const S = {
  page: { minHeight: '100vh', background: 'linear-gradient(135deg, #0F2A2A 0%, #1B6B6B 100%)', display: 'flex', alignItems: 'center', justifyContent: 'center', fontFamily: "'Segoe UI', sans-serif" },
  card: { background: '#fff', borderRadius: '16px', padding: '40px 36px', width: '100%', maxWidth: '420px', boxShadow: '0 20px 60px rgba(0,0,0,0.3)' },
  header: { textAlign: 'center', marginBottom: '28px' },
  logo: { width: '64px', height: '64px', display: 'block', margin: '0 auto 8px' },
  ayuda: { margin: 0, color: '#555', fontSize: '13px', lineHeight: 1.45 },
  ok: { background: '#EEF8F1', color: '#1E6B3A', padding: '10px 14px', borderRadius: '8px', fontSize: '13px', textAlign: 'center' },
  link: { background: 'none', border: 'none', color: '#1B6B6B', fontSize: '13px', fontWeight: '600', cursor: 'pointer', textDecoration: 'underline', padding: '4px', alignSelf: 'center' },
  logoText: { fontSize: '40px', fontWeight: '800', letterSpacing: '2px' },
  logoSub: { color: '#888', fontSize: '12px', margin: '4px 0 0' },
  title: { textAlign: 'center', fontSize: '20px', fontWeight: '700', color: '#0F2A2A', marginBottom: '24px' },
  form: { display: 'flex', flexDirection: 'column', gap: '16px' },
  field: { display: 'flex', flexDirection: 'column', gap: '6px' },
  label: { fontSize: '13px', fontWeight: '600', color: '#333' },
  input: { padding: '12px 14px', borderRadius: '8px', border: '1.5px solid #ddd', fontSize: '14px', outline: 'none', background: '#fff', color: '#333' },
  error: { background: '#FFF3F3', color: '#D32F2F', padding: '10px 14px', borderRadius: '8px', fontSize: '13px', textAlign: 'center' },
  btn: { background: 'linear-gradient(135deg, #1B6B6B, #2A9090)', color: '#fff', border: 'none', borderRadius: '8px', padding: '13px', fontSize: '15px', fontWeight: '700', cursor: 'pointer', marginTop: '4px' },
  footer: { textAlign: 'center', color: '#aaa', fontSize: '12px', marginTop: '20px', marginBottom: 0 },
};