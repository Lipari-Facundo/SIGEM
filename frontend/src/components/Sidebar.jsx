import { useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import NotificationBell from './NotificationBell';
import { guardiaService } from '../services/api';
import { useEffect, useState } from 'react';
import './Sidebar.css';
import { useControlMovilEstado } from '../context/ControlMovilEstadoContext';

const items = [
  { path: '/dashboard',          label: 'Panel de control',   icon: '🏠', roles: ['ADM','ENF','JEF','DES','DIR'] },
  { path: '/tablero',            label: 'Tablero gerencial',   icon: '📊', roles: ['DIR','ADM'] },
  { path: '/guardias',           label: 'Guardia',           icon: '🩺', roles: ['ENF','JEF'] },
  { path: '/panel-enfermeros',   label: 'Panel de enfermeros', icon: '🧑', roles: ['JEF'] },
  { path: '/inventario',          label: 'Inventario Móvil',  icon: '🎒', roles: ['ENF'] },
  { path: '/control-movil',       label: 'Control de Móvil', icon: '✅', roles: ['ENF'] },
  { path: '/informes-control',    label: 'Informes de Control', icon: '📑', roles: ['JEF','ADM','DIR'], requiresCentralShift: true },
  { path: '/existencias-movil',   label: 'Existencias del Móvil', icon: '📦', roles: ['JEF'] },
  { path: '/solicitudes-reposicion', label: 'Reposiciones',    icon: '📋', roles: ['ADM','JEF','ENF'], requiresCentralShift: true },
  { path: '/reposicion-interna-enfermeria', label: 'Solicitud interna', icon: '🧾', roles: ['ADM','JEF'], requiresCentralShift: true },
  { path: '/deposito-central',    label: 'Depósito central', icon: '🏥', roles: ['JEF','ADM'], requiresCentralShift: true },
  { path: '/equipos-medicos',     label: 'Equipos médicos', icon: '🧰', roles: ['JEF','ADM'], requiresCentralShift: false },
  { path: '/incidentes',         label: 'Incidentes',        icon: '📋', roles: ['ENF','DES'] },
  { path: '/usuarios',           label: 'Usuarios',          icon: '👥', roles: ['ADM'] },
  { path: '/moviles',            label: 'Gestión de Móviles', icon: '🚑', roles: ['ADM'] },
];

const rolLabels = {
  ADM: 'Administrador',
  ENF: 'Enfermero',
  JEF: 'Coordinador de Enfermería',
  DES: 'Despachador',
  DIR: 'Directivo',
};

export default function Sidebar() {
  const navigate  = useNavigate();
  const location  = useLocation();
  const { user, logout } = useAuth();
  const { controlPendiente } = useControlMovilEstado();
  const [guardiaCentralActiva, setGuardiaCentralActiva] = useState(false);

  useEffect(() => {
    if (user?.rol !== 'JEF') {
      setGuardiaCentralActiva(false);
      return;
    }
    let vigente = true;
    const actualizarGuardiaCentral = () => {
      guardiaService.listar().then(response => {
        const centralActiva = (response.data || []).some(
          guardia => guardia.estado === 'ACTIVA' && guardia.tipoGuardia === 'CENTRAL'
        );
        if (vigente) setGuardiaCentralActiva(centralActiva);
      }).catch(() => { if (vigente) setGuardiaCentralActiva(false); });
    };
    actualizarGuardiaCentral();
    window.addEventListener('sigem:guardia-actualizada', actualizarGuardiaCentral);
    return () => {
      vigente = false;
      window.removeEventListener('sigem:guardia-actualizada', actualizarGuardiaCentral);
    };
  }, [user?.rol]);

  const [isOpen, setIsOpen] = useState(false);

  useEffect(() => {
    const closeOnEscape = (event) => {
      if (event.key === 'Escape') setIsOpen(false);
    };
    window.addEventListener('keydown', closeOnEscape);
    return () => window.removeEventListener('keydown', closeOnEscape);
  }, []);

  useEffect(() => {
    setIsOpen(false);
  }, [location.pathname]);

  const closeMobileSidebar = () => setIsOpen(false);

  useEffect(() => {
    document.body.style.overflow = isOpen ? 'hidden' : '';
    return () => { document.body.style.overflow = ''; };
  }, [isOpen]);

  return (
    <>
      <button
        type="button"
        className="sigem-menu-button"
        onClick={() => setIsOpen(true)}
        aria-label="Abrir menú de navegación"
        aria-expanded={isOpen}
      >
        ☰
      </button>

      {isOpen && (
        <button
          type="button"
          className="sigem-sidebar-overlay"
          onClick={closeMobileSidebar}
          aria-label="Cerrar menú de navegación"
        />
      )}

      <aside className={`sigem-sidebar ${isOpen ? 'is-open' : ''}`} style={S.sidebar}>
        <button
          type="button"
          className="sigem-sidebar-close"
          onClick={closeMobileSidebar}
          aria-label="Cerrar menú"
        >
          ×
        </button>
      <div style={S.logo}>
        <img src="/favicon.png" alt="" style={S.logoImg} />
        <div>
          <div style={S.logoText}>SIGEM</div>
          <div style={S.logoSub}>Desarrollo de la salud</div>
        </div>
        <div className="sigem-sidebar-campana" style={S.campana}>
          <NotificationBell controlPendiente={controlPendiente} />
        </div>
      </div>

      <nav style={S.nav}>
        {items
          .filter(i => i.roles.includes(user?.rol)
            && (!i.requiresCentralShift || user?.rol !== 'JEF' || guardiaCentralActiva))
          .map(item => (
            <button
              key={item.path}
              onClick={() => { navigate(item.path); closeMobileSidebar(); }}
              style={{
                ...S.navItem,
                ...(location.pathname === item.path
                  || (item.path === '/solicitudes-reposicion'
                    && location.pathname.startsWith(`${item.path}/`)) ? S.navActive : {}),
                ...(item.path === '/control-movil' && controlPendiente ? S.controlPending : {}),
              }}
              className={item.path === '/control-movil' && controlPendiente ? 'sigem-control-pending' : undefined}
            >
              <span style={S.navIcon}>{item.icon}</span>
              {item.label}
              {item.path === '/control-movil' && controlPendiente && (
                <span style={S.controlPendingBadge}>Pendiente</span>
              )}
            </button>
          ))}
        {user?.rol === 'JEF' && !guardiaCentralActiva && (
          <div style={S.centralShiftHint}>Iniciá tu guardia central para habilitar informes, depósito y reposiciones.</div>
        )}
      </nav>

      <div style={S.userBox}>
        <div style={S.avatar}>
          {user?.nombre?.charAt(0)}{user?.apellido?.charAt(0)}
        </div>
        <div style={S.userInfo}>
          <div style={S.userName}>{user?.nombre} {user?.apellido}</div>
          <div style={S.userRol}>{rolLabels[user?.rol]}</div>
        </div>
        <button
          onClick={() => { logout(); navigate('/login'); }}
          style={S.logoutBtn}
          title="Cerrar sesión"
        >
          Salir
        </button>
      </div>
      </aside>
    </>
  );
}

const S = {
  sidebar: {
    width: '220px',
    // Fija en pantalla: acompaña el scroll y, si el menú es largo, scrollea por dentro.
    position: 'sticky',
    top: 0,
    alignSelf: 'flex-start',
    height: '100vh',
    overflowY: 'auto',
    boxSizing: 'border-box',
    background: 'var(--color-surface)',
    borderRight: '1px solid var(--color-border)',
    display: 'flex',
    flexDirection: 'column',
    flexShrink: 0,
    padding: '1.2rem 0.9rem',
    gap: '0.9rem',
    color: 'var(--color-text-primary)',
  },
  campana: { marginLeft: 'auto' },
  logo: {
    display: 'flex',
    alignItems: 'center',
    gap: 'var(--spacing-3)',
    paddingBottom: 'var(--spacing-3)',
    borderBottom: '1px solid var(--color-border)',
  },
  logoImg: { width: '2.3rem', height: '2.3rem', flexShrink: 0, objectFit: 'contain' },
  logoIcon: {
    width: '2.3rem',
    height: '2.3rem',
    borderRadius: 'var(--radius-md)',
    display: 'grid',
    placeItems: 'center',
    background: 'var(--color-primary-soft)',
    color: 'var(--color-primary)',
    fontSize: '1rem',
  },
  logoText: {
    color: 'var(--color-text-primary)',
    fontSize: '0.98rem',
    fontWeight: 800,
    letterSpacing: '0.08em',
  },
  logoSub: {
    color: 'var(--color-text-secondary)',
    fontSize: '0.72rem',
    letterSpacing: '0.08em',
    textTransform: 'uppercase',
  },
  nav: {
    flex: 1,
    overflowY: 'auto',
    padding: 'var(--spacing-3) 0 0',
    display: 'flex',
    flexDirection: 'column',
    gap: '0.2rem',
  },
  navItem: {
    display: 'flex',
    alignItems: 'center',
    gap: 'var(--spacing-3)',
    background: 'transparent',
    border: 'none',
    color: 'var(--color-text-secondary)',
    padding: '0.8rem 0.95rem',
    borderRadius: 'var(--radius-md)',
    textAlign: 'left',
    cursor: 'pointer',
    fontSize: '0.92rem',
    width: '100%',
    fontWeight: 600,
    transition: 'background var(--transition-base), color var(--transition-base)',
  },
  centralShiftHint: {
    margin: 'var(--spacing-2) 0',
    padding: 'var(--spacing-3)',
    color: 'var(--color-text-secondary)',
    background: 'var(--color-surface-muted)',
    borderRadius: 'var(--radius-sm)',
    fontSize: 'var(--font-size-xs)',
    lineHeight: 1.35,
  },
  navActive: {
    background: 'var(--color-primary-soft)',
    color: 'var(--color-primary-strong)',
  },
  controlPending: {
    outline: '2px solid var(--color-warning)',
    boxShadow: '0 0 0 4px rgba(245, 158, 11, 0.18)',
  },
  controlPendingBadge: {
    marginLeft: 'auto',
    padding: '0.12rem 0.35rem',
    borderRadius: 'var(--radius-pill)',
    background: '#fff2d6',
    color: '#8a4b08',
    fontSize: '0.62rem',
    fontWeight: 800,
    textTransform: 'uppercase',
  },
  navIcon: {
    fontSize: '0.95rem',
    width: '1.4rem',
    textAlign: 'center',
  },
  userBox: {
    marginTop: 'auto',
    display: 'flex',
    alignItems: 'center',
    gap: 'var(--spacing-3)',
    padding: 'var(--spacing-3) 0',
    borderTop: '1px solid var(--color-border)',
    position: 'sticky',
    bottom: '0',
    background: 'var(--color-surface)',
  },
  avatar: {
    width: '2.6rem',
    height: '2.6rem',
    borderRadius: '50%',
    flexShrink: 0,
    background: 'linear-gradient(135deg, var(--color-primary), var(--color-success))',
    color: 'var(--color-on-primary)',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    fontWeight: 700,
    fontSize: '0.95rem',
  },
  userInfo: {
    flex: 1,
    minWidth: 0,
  },
  userName: {
    color: 'var(--color-text-primary)',
    fontSize: '0.92rem',
    fontWeight: 700,
    whiteSpace: 'nowrap',
    overflow: 'hidden',
    textOverflow: 'ellipsis',
  },
  userRol: {
    color: 'var(--color-text-secondary)',
    fontSize: '0.72rem',
  },
  logoutBtn: {
    background: 'var(--color-primary-soft)',
    border: 'none',
    color: 'var(--color-primary-strong)',
    cursor: 'pointer',
    fontSize: '0.82rem',
    fontWeight: 700,
    padding: '0.4rem 0.65rem',
    borderRadius: 'var(--radius-pill)',
    flexShrink: 0,
    transition: 'background var(--transition-base), color var(--transition-base)',
  },
};