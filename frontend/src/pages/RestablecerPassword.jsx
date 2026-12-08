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
    <div style={S.field}>
      <label style={S.label} htmlFor={nombre}>{etiqueta}</label>
      <CampoPassword id={nombre} style={S.input} placeholder="••••••••" autoComplete="new-password"
        value={form[nombre]} onChange={(e) => setForm({ ...form, [nombre]: e.target.value })}
        className={errores[nombre] ? 'campo-invalido' : undefined} aria-invalid={Boolean(errores[nombre])} />
      {errores[nombre] && <small className="campo-error" role="alert">{errores[nombre]}</small>}
    </div>
  );

  return (
    <div style={S.page}>
      <div style={S.card}>
        <img src="/favicon1.svg" alt="SIGEM" style={S.logo} />
        <h2 style={S.title}>Restablecer contraseña</h2>
        {!token ? (
          <div style={S.error} role="alert">El enlace no es válido. Pedí uno nuevo desde el inicio de sesión.</div>
        ) : listo ? (
          <div style={S.ok} role="status">{listo}</div>
        ) : (
          <form onSubmit={handleSubmit} style={S.form} noValidate>
            <p style={S.texto}>Elegí una contraseña nueva: mínimo 8 caracteres, con una mayúscula, una minúscula y un número.</p>
            {campo('passwordNueva', 'Contraseña nueva')}
            {campo('confirmar', 'Repetir contraseña nueva')}
            {error && <div style={S.error} role="alert">{error}</div>}
            <button type="submit" style={S.btn} disabled={loading}>
              {loading ? 'Guardando...' : 'Guardar contraseña'}
            </button>
          </form>
        )}
        <Link to="/login" style={S.link}>← Ir al inicio de sesión</Link>
      </div>
    </div>
  );
}

const S = {
  page: { minHeight: '100vh', background: 'linear-gradient(135deg, #0F2A2A 0%, #1B6B6B 100%)', display: 'flex', alignItems: 'center', justifyContent: 'center', fontFamily: "'Segoe UI', sans-serif", padding: '16px' },
  card: { background: '#fff', borderRadius: '16px', padding: '36px 32px', width: '100%', maxWidth: '440px', boxShadow: '0 20px 60px rgba(0,0,0,0.3)', display: 'flex', flexDirection: 'column', gap: '12px' },
  logo: { width: '52px', height: '52px', display: 'block', margin: '0 auto' },
  title: { textAlign: 'center', fontSize: '20px', fontWeight: '700', color: '#0F2A2A', margin: 0 },
  texto: { color: '#555', fontSize: '13px', lineHeight: 1.5, margin: 0 },
  form: { display: 'flex', flexDirection: 'column', gap: '14px' },
  field: { display: 'flex', flexDirection: 'column', gap: '6px' },
  label: { fontSize: '13px', fontWeight: '600', color: '#333' },
  input: { padding: '12px 14px', borderRadius: '8px', border: '1.5px solid #ddd', fontSize: '14px', outline: 'none', background: '#fff', color: '#333' },
  error: { background: '#FFF3F3', color: '#D32F2F', padding: '10px 14px', borderRadius: '8px', fontSize: '13px', textAlign: 'center' },
  ok: { background: '#EEF8F1', color: '#1E6B3A', padding: '10px 14px', borderRadius: '8px', fontSize: '13px', textAlign: 'center' },
  btn: { background: 'linear-gradient(135deg, #1B6B6B, #2A9090)', color: '#fff', border: 'none', borderRadius: '8px', padding: '13px', fontSize: '15px', fontWeight: '700', cursor: 'pointer' },
  link: { color: '#1B6B6B', fontSize: '13px', fontWeight: '600', textAlign: 'center' },
};
