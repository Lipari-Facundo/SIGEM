import { useNavigate, useLocation } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useTema } from '../context/TemaContext';
import NotificationBell from './NotificationBell';
import { guardiaService } from '../services/api';
import { useEffect, useState } from 'react';
import './Sidebar.css';
import { useControlMovilEstado } from '../context/ControlMovilEstadoContext';
import Icono from './ui/Icono';
import useMediaQuery from '../hooks/useMediaQuery';
import { ROL_LABELS, seccionesVisibles } from '../utils/navegacion';

export default function Sidebar() {
  const navigate  = useNavigate();
  const location  = useLocation();
  const { user, logout } = useAuth();
  const { tema, alternarTema } = useTema();
  const textoTema = tema === 'oscuro' ? 'Usar modo claro' : 'Usar modo oscuro';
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

  const esMovil = useMediaQuery('(max-width: 900px)');
  const campana = <NotificationBell controlPendiente={controlPendiente} />;
  const itemsVisibles = seccionesVisibles(user?.rol, guardiaCentralActiva);
  const estaActivo = (path) => location.pathname === path
    || (path === '/solicitudes-reposicion' && location.pathname.startsWith(`${path}/`));

  return (
    <>
      {/* Barra superior: solo en pantallas chicas. Reserva su alto para no tapar el contenido. */}
      <header className="sigem-topbar">
        <button
          type="button"
          className="sigem-topbar__menu"
          onClick={() => setIsOpen(true)}
          aria-label="Abrir menú de navegación"
          aria-expanded={isOpen}
          aria-controls="sigem-sidebar"
        >
          <Icono nombre="menu" tamano={22} />
        </button>
        <img src="/favicon.png" alt="" className="sigem-topbar__logo" />
        <span className="sigem-topbar__marca">SIGEM</span>
        {esMovil && <div className="sigem-topbar__campana">{campana}</div>}
      </header>

      {isOpen && (
        <button
          type="button"
          className="sigem-sidebar-overlay"
          onClick={closeMobileSidebar}
          aria-label="Cerrar menú de navegación"
          tabIndex={-1}
        />
      )}

      <aside id="sigem-sidebar" className={`sigem-sidebar ${isOpen ? 'is-open' : ''}`} aria-label="Navegación principal">
        <div className="sigem-sidebar__marca">
          <img src="/favicon.png" alt="" className="sigem-sidebar__logo" />
          <div className="sigem-sidebar__textos">
            <div className="sigem-sidebar__nombre">SIGEM</div>
            <div className="sigem-sidebar__sub">Desarrollo de la salud</div>
          </div>
          {!esMovil && <div className="sigem-sidebar__campana">{campana}</div>}
          <button
            type="button"
            className="sigem-sidebar__cerrar"
            onClick={closeMobileSidebar}
            aria-label="Cerrar menú"
          >
            <Icono nombre="cerrar" />
          </button>
        </div>

        <nav className="sigem-sidebar__nav">
          {itemsVisibles.map(item => {
            const activo = estaActivo(item.path);
            const pendiente = item.path === '/control-movil' && controlPendiente;
            return (
              <button
                type="button"
                key={item.path}
                onClick={() => { navigate(item.path); closeMobileSidebar(); }}
                className={`sigem-nav-item${activo ? ' is-active' : ''}${pendiente ? ' is-pending' : ''}`}
                aria-current={activo ? 'page' : undefined}
              >
                <Icono nombre={item.icon} />
                <span className="sigem-nav-item__texto">{item.label}</span>
                {pendiente && <span className="sigem-nav-item__badge">Pendiente</span>}
              </button>
            );
          })}
          {user?.rol === 'JEF' && !guardiaCentralActiva && (
            <p className="sigem-sidebar__aviso">
              <Icono nombre="info" tamano={16} />
              Iniciá tu guardia central para habilitar informes, depósito y reposiciones.
            </p>
          )}
        </nav>

        <button type="button" onClick={alternarTema} className="sigem-sidebar__tema" aria-label={textoTema}>
          <Icono nombre={tema === 'oscuro' ? 'sol' : 'luna'} tamano={18} />
          <span>{tema === 'oscuro' ? 'Modo claro' : 'Modo oscuro'}</span>
        </button>

        <div className="sigem-sidebar__usuario">
          <div className="sigem-sidebar__avatar" aria-hidden="true">
            {user?.nombre?.charAt(0)}{user?.apellido?.charAt(0)}
          </div>
          <div className="sigem-sidebar__usuario-datos">
            <div className="sigem-sidebar__usuario-nombre" title={`${user?.nombre ?? ''} ${user?.apellido ?? ''}`}>
              {user?.nombre} {user?.apellido}
            </div>
            <div className="sigem-sidebar__usuario-rol">{ROL_LABELS[user?.rol]}</div>
          </div>
          <button
            type="button"
            onClick={() => { logout(); navigate('/login'); }}
            className="sigem-sidebar__salir"
            aria-label="Cerrar sesión"
            title="Cerrar sesión"
          >
            <Icono nombre="salir" tamano={18} />
          </button>
        </div>
      </aside>
    </>
  );
}
