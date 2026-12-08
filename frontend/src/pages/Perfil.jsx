import { useState, useEffect, useId, useRef } from 'react';
import { usuarioService } from '../services/api';
import { useAuth } from '../context/AuthContext';
import Sidebar from '../components/Sidebar';
import Icono from '../components/ui/Icono';
import { reglas, validar, hayErrores, hoyIso, MENSAJE_REVISAR } from '../utils/validaciones';

const ROL_LABEL = {
  ADM: 'Administrador', ENF: 'Enfermero', JEF: 'Coordinador de Enfermería',
  DES: 'Despachador', DIR: 'Directivo',
};

const ROL_COLOR = {
  ADM: 'var(--color-primary)', ENF: 'var(--color-success)', JEF: 'var(--color-info)',
  DES: 'var(--color-danger)', DIR: 'var(--color-accent)',
};

// Versión translúcida de un color (sirve igual para tokens var(--...) y para hex)
const tinte = (color, porcentaje) => `color-mix(in srgb, ${color} ${porcentaje}%, transparent)`;

const ESQUEMA_PERFIL = {
  nombre:          [reglas.requerido('El nombre es obligatorio.'), reglas.nombrePersona, reglas.largoMaximo(100)],
  apellido:        [reglas.requerido('El apellido es obligatorio.'), reglas.nombrePersona, reglas.largoMaximo(100)],
  dni:             [reglas.dni],
  fechaNacimiento: [reglas.fechaPasada],
  domicilio:       [reglas.conLetras, reglas.largoMaximo(500)],
  email:           [reglas.requerido('El correo electrónico es obligatorio.'), reglas.email],
  telefono:        [reglas.telefono],
  password:        [reglas.passwordSegura],
  confirmPassword: [(valor, todos) => (todos.password && valor !== todos.password ? 'Las contraseñas no coinciden.' : '')],
};

export default function Perfil() {
  const { user, login } = useAuth();
  const [perfil, setPerfil] = useState(null);
  const [form, setForm] = useState({});
  const [erroresCampo, setErroresCampo] = useState({});
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [loading, setLoading] = useState(false);
  const [msg, setMsg] = useState('');
  const [error, setError] = useState('');
  const [previewFoto, setPreviewFoto] = useState(null);
  const fileRef = useRef();

  // Hook simple para detectar ancho de pantalla (Responsividad en JS)
  const [isMobile, setIsMobile] = useState(window.innerWidth < 768);

  useEffect(() => {
    const handleResize = () => setIsMobile(window.innerWidth < 768);
    window.addEventListener('resize', handleResize);
    cargarPerfil();
    return () => window.removeEventListener('resize', handleResize);
  }, []);

  const cargarPerfil = async () => {
    try {
      const res = await usuarioService.miPerfil();
      const data = res.data;
      setPerfil(data);
      setForm({
        nombre: data.nombre || '',
        apellido: data.apellido || '',
        email: data.email || '',
        dni: data.dni || '',
        telefono: data.telefono || '',
        fechaNacimiento: data.fechaNacimiento || '',
        domicilio: data.domicilio || '',
        fotoPerfil: data.fotoPerfil || '',
      });
      setPreviewFoto(data.fotoPerfil || null);
    } catch (e) {
      setError(e.response?.data?.message || 'No se pudo cargar el perfil. Intentá nuevamente.');
    }
  };

  const handleFotoChange = (e) => {
    const file = e.target.files[0];
    if (!file) return;
    if (file.size > 2 * 1024 * 1024) {
      setError('La imagen no puede superar los 2 MB.');
      return;
    }
    const reader = new FileReader();
    reader.onload = (ev) => {
      const base64 = ev.target.result;
      setPreviewFoto(base64);
      setForm((f) => ({ ...f, fotoPerfil: base64 }));
    };
    reader.readAsDataURL(file);
  };

  const guardar = async () => {
    setError('');
    setMsg('');
    const errores = validar({ ...form, password, confirmPassword }, ESQUEMA_PERFIL);
    setErroresCampo(errores);
    if (hayErrores(errores)) {
      setError(MENSAJE_REVISAR);
      return;
    }
    setLoading(true);
    try {
      const payload = { ...form };
      if (password) payload.password = password;
      const res = await usuarioService.actualizarMiPerfil(payload);
      const updated = res.data;
      login(
        { ...user, nombre: updated.nombre, apellido: updated.apellido, fotoPerfil: updated.fotoPerfil },
        localStorage.getItem('token')
      );
      setPassword('');
      setConfirmPassword('');
      showMsg('Perfil actualizado correctamente');
      await cargarPerfil();
    } catch (e) {
      setError(e.response?.data?.message || 'Error al guardar los cambios.');
    } finally {
      setLoading(false);
    }
  };

  const showMsg = (text) => {
    setMsg(text);
    setTimeout(() => setMsg(''), 3500);
  };

  const initials = perfil
    ? `${perfil.nombre?.charAt(0) || ''}${perfil.apellido?.charAt(0) || ''}`
    : '??';

  const rolColor = ROL_COLOR[perfil?.rol] || 'var(--color-primary)';

  return (
    <div style={S.page}>
      <Sidebar />

      <main style={S.main}>
        {/* ── Hero ── */}
        <div style={{ 
          ...S.hero, 
          background: `linear-gradient(135deg, ${tinte(rolColor, 13)} 0%, var(--color-surface-hover) 100%)`,
          flexDirection: isMobile ? 'column' : 'row',
          textAlign: isMobile ? 'center' : 'left'
        }}>
          <div style={S.avatarWrap}>
            {previewFoto ? (
              <img src={previewFoto} alt="Foto de perfil" style={S.avatarImg} />
            ) : (
              <div style={{ ...S.avatarPlaceholder, background: `linear-gradient(135deg, ${rolColor}, ${tinte(rolColor, 60)})` }}>
                <span style={S.initials}>{initials}</span>
              </div>
            )}
            <button type="button" style={S.cameraBtn} onClick={() => fileRef.current.click()} title="Cambiar foto" aria-label="Cambiar foto de perfil">
              <span aria-hidden="true" style={{ color: 'var(--color-on-primary)', fontSize: '0.8rem', lineHeight: 1 }}>✎</span>
            </button>
            <input
              ref={fileRef}
              type="file"
              accept="image/*"
              style={{ display: 'none' }}
              onChange={handleFotoChange}
            />
          </div>
          
          <div style={S.heroInfo}>
            <h1 style={S.heroName}>{perfil?.nombre} {perfil?.apellido}</h1>
            <div style={{ ...S.heroBadges, justifyContent: isMobile ? 'center' : 'flex-start' }}>
              <span style={{ ...S.badge, background: tinte(rolColor, 13), color: rolColor, border: `1px solid ${tinte(rolColor, 27)}` }}>
                {ROL_LABEL[perfil?.rol] || perfil?.rol}
              </span>
              <span style={S.badgeUser}>@{perfil?.username}</span>
            </div>
          </div>
        </div>

        {/* ── Mensajes ── */}
        <div style={S.container}>
          {msg && <div style={S.msgOk} role="status">{msg}</div>}
          {error && <div style={S.msgErr} role="alert">{error}</div>}

          <div style={{ ...S.grid, gridTemplateColumns: isMobile ? '1fr' : 'repeat(2, minmax(420px, 1fr))', gap: isMobile ? '14px' : '18px' }}>
            {/* ── Información Personal ── */}
            <section style={S.card}>
              <h2 style={S.cardTitle}>
                <span style={S.cardIcon}><Icono nombre="usuarios" tamano={18} /></span> Información personal
              </h2>
              <div style={{ ...S.formGrid, gridTemplateColumns: isMobile ? '1fr' : '1fr 1fr', alignItems: 'start' }}>
                <Field label="Nombre *" error={erroresCampo.nombre} value={form.nombre} onChange={(v) => setForm({ ...form, nombre: v })} />
                <Field label="Apellido *" error={erroresCampo.apellido} value={form.apellido} onChange={(v) => setForm({ ...form, apellido: v })} />
                <Field label="DNI" error={erroresCampo.dni} value={form.dni} onChange={(v) => setForm({ ...form, dni: v })} placeholder="Sin puntos" />
                <Field label="Fecha Nac." error={erroresCampo.fechaNacimiento} type="date" max={hoyIso()} value={form.fechaNacimiento} onChange={(v) => setForm({ ...form, fechaNacimiento: v })} />
                <Field label="Domicilio" error={erroresCampo.domicilio} value={form.domicilio} onChange={(v) => setForm({ ...form, domicilio: v })} span={2} placeholder="Calle, número, ciudad" />
              </div>
            </section>

            {/* ── Contacto ── */}
            <section style={S.card}>
              <h2 style={S.cardTitle}>
                <span style={S.cardIcon}><Icono nombre="informe" tamano={18} /></span> Contacto y Sistema
              </h2>
              <div style={{ ...S.formGrid, gridTemplateColumns: isMobile ? '1fr' : '1fr 1fr', marginBottom: '20px' }}>
                <Field label="Correo electrónico *" error={erroresCampo.email} type="email" value={form.email} onChange={(v) => setForm({ ...form, email: v })} />
                <Field label="Teléfono" error={erroresCampo.telefono} value={form.telefono} onChange={(v) => setForm({ ...form, telefono: v })} />
              </div>
              <div style={S.readOnly}>
                <span style={S.readLabel}>Usuario</span>
                <span style={S.readValue}>{perfil?.username}</span>
              </div>
              <div style={S.readOnly}>
                <span style={S.readLabel}>Rol</span>
                <span style={{ ...S.readValue, color: rolColor }}>{ROL_LABEL[perfil?.rol]}</span>
              </div>
            </section>

            {/* ── Seguridad ── */}
            <section style={{ ...S.card, gridColumn: isMobile ? 'span 1' : '1 / -1' }}>
              <h2 style={S.cardTitle}>
                <span style={S.cardIcon}><Icono nombre="control" tamano={18} /></span> Seguridad
              </h2>
              <p style={S.cardHint}>Completar solo si desea cambiar la clave actual.</p>
              <div style={{ ...S.formGrid, gridTemplateColumns: isMobile ? '1fr' : '1fr 1fr', gap: '12px' }}>
                <Field label="Nueva contraseña" error={erroresCampo.password} type="password" value={password} onChange={setPassword} />
                <Field label="Confirmar contraseña" error={erroresCampo.confirmPassword} type="password" value={confirmPassword} onChange={setConfirmPassword} />
              </div>
              <div style={S.actions}>
                <button type="button" onClick={guardar} className="ui-btn ui-btn--primary ui-btn--lg" style={{ width: isMobile ? '100%' : 'auto' }} disabled={loading} aria-busy={loading || undefined}>
                  {loading ? 'Guardando…' : 'Guardar cambios'}
                </button>
              </div>
            </section>
          </div>
        </div>
      </main>
    </div>
  );
}

function Field({ label, value, onChange, type = 'text', placeholder = '', span = 1, error, max }) {
  const id = useId();
  return (
    <div style={{ gridColumn: span === 2 ? '1 / -1' : 'span 1', display: 'flex', flexDirection: 'column', gap: '6px' }}>
      <label style={S.label} htmlFor={id}>{label}</label>
      <input
        id={id}
        type={type}
        value={value || ''}
        placeholder={placeholder}
        max={max}
        onChange={(e) => onChange(e.target.value)}
        style={S.input}
        className={error ? 'campo-invalido' : undefined}
        aria-invalid={Boolean(error)}
        aria-describedby={error ? `${id}-error` : undefined}
      />
      {error && <small id={`${id}-error`} className="campo-error" role="alert">{error}</small>}
    </div>
  );
}

const S = {
  page: { display: 'flex', minHeight: '100vh', background: 'var(--color-surface-hover)', fontFamily: "'Inter', system-ui, sans-serif", overflowX: 'clip' },
  main: { flex: 1, display: 'flex', flexDirection: 'column', minWidth: 0, overflowX: 'clip' },
  container: { padding: '12px 16px 18px', maxWidth: '1320px', margin: '0 auto', width: '100%', boxSizing: 'border-box' },

  // Hero Dinámico
  hero: { display: 'flex', alignItems: 'center', gap: '14px', padding: '12px 18px', marginBottom: '12px', borderRadius: '18px', border: '1px solid var(--color-surface-muted)', boxShadow: '0 12px 24px rgba(15,42,42,0.06)' },
  avatarWrap: { position: 'relative', display: 'inline-block' },
  avatarImg: { width: '78px', height: '78px', borderRadius: '50%', objectFit: 'cover', border: '3px solid var(--color-surface)', boxShadow: '0 8px 18px rgba(0,0,0,0.12)' },
  avatarPlaceholder: { width: '78px', height: '78px', borderRadius: '50%', display: 'flex', alignItems: 'center', justifyContent: 'center', border: '3px solid var(--color-surface)', boxShadow: '0 8px 18px rgba(0,0,0,0.12)' },
  initials: { color: 'var(--color-on-primary)', fontSize: '28px', fontWeight: '800' },
  cameraBtn: { position: 'absolute', bottom: '-1px', right: '-1px', width: '30px', height: '30px', borderRadius: '50%', border: '3px solid var(--color-surface)', background: 'var(--color-primary)', cursor: 'pointer', display: 'flex', alignItems: 'center', justifyContent: 'center', color: 'var(--color-on-primary)' },
  
  heroInfo: { flex: 1, display: 'flex', flexDirection: 'column', justifyContent: 'center' },
  heroName: { fontSize: 'clamp(1.4rem, 4vw, 1.85rem)', fontWeight: '800', color: 'var(--color-text-primary)', margin: '0 0 6px' },
  heroBadges: { display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' },
  badge: { padding: '6px 14px', borderRadius: '999px', fontSize: '13px', fontWeight: '700' },
  badgeUser: { color: 'var(--color-text-primary)', fontSize: '14px', fontWeight: '600', border: '1px solid var(--color-info-soft)', padding: '6px 14px', borderRadius: '999px', background: 'var(--color-surface-alt)' }, 

  // Grid Simétrico
  grid: { 
    display: 'grid', 
    gridTemplateColumns: 'repeat(auto-fit, minmax(420px, 1fr))', 
    gridAutoRows: '1fr',
    gap: '12px',
    width: '100%',
    alignItems: 'stretch'
  },
  card: { 
    background: 'var(--color-surface)', 
    borderRadius: '18px', 
    padding: '16px', 
    boxShadow: '0 14px 30px rgba(15,42,42,0.06)',
    display: 'flex',
    flexDirection: 'column',
    height: '100%',
    border: '1px solid var(--color-surface-muted)'
  },
  cardTitle: { fontSize: '15px', fontWeight: '700', color: 'var(--color-primary-strong)', margin: '0 0 12px', display: 'flex', alignItems: 'center', gap: '10px' },
  cardIcon: { display: 'inline-grid', placeItems: 'center', width: '30px', height: '30px', borderRadius: 'var(--radius-sm)', background: 'var(--color-primary-soft)', color: 'var(--color-primary-strong)' },
  cardHint: { color: 'var(--color-text-secondary)', fontSize: '13px', marginBottom: '12px', marginTop: '0' },

  formGrid: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px' },
  label: { fontSize: '12px', fontWeight: '700', color: 'var(--color-text-secondary)', textTransform: 'uppercase', letterSpacing: '0.75px' },
  input: { padding: '12px 14px', borderRadius: '14px', border: '1px solid var(--color-border)', fontSize: '14px', background: 'var(--color-surface)', color: 'var(--color-text-primary)', width: '100%', boxSizing: 'border-box', minHeight: '48px' },

  readOnly: { display: 'flex', justifyContent: 'space-between', padding: '12px 0', borderTop: '1px solid var(--color-surface-muted)' },
  readLabel: { fontSize: '12px', color: 'var(--color-text-secondary)', fontWeight: '700' },
  readValue: { fontSize: '14px', fontWeight: '700', color: 'var(--color-text-primary)' },

  actions: { marginTop: '14px', display: 'flex', justifyContent: 'flex-end' },
  msgOk: { background: 'var(--color-success-soft)', color: 'var(--color-success-strong)', padding: '14px 16px', borderRadius: '12px', marginBottom: '18px', fontWeight: '600', textAlign: 'center' },
  msgErr: { background: 'var(--color-danger-soft)', color: 'var(--color-danger-strong)', padding: '14px 16px', borderRadius: '12px', marginBottom: '18px', fontWeight: '600', textAlign: 'center' },
};