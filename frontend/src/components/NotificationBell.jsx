import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';

/** Segundos que la alerta emergente queda en pantalla antes de ocultarse sola. */
const DURACION_ALERTA_MS = 8000;
const CLAVE_DESCARTADAS = 'sigem-alertas-descartadas';

function leerDescartadas() {
  try {
    return JSON.parse(sessionStorage.getItem(CLAVE_DESCARTADAS) || '[]');
  } catch {
    return [];
  }
}
import { useNavigate } from 'react-router-dom';
import useNotificaciones from '../hooks/useNotificaciones';
import { useAuth } from '../context/AuthContext';
import { fechaServidor } from '../utils/fechas';

function tiempoRelativo(fecha) {
  const segundos = Math.max(0, Math.floor((Date.now() - fechaServidor(fecha).getTime()) / 1000));
  if (segundos < 60) return 'Hace unos segundos';
  const minutos = Math.floor(segundos / 60);
  if (minutos < 60) return `Hace ${minutos} min`;
  const horas = Math.floor(minutos / 60);
  if (horas < 24) return `Hace ${horas} h`;
  return `Hace ${Math.floor(horas / 24)} d`;
}

function contenidoNotificacion(notificacion, rol) {
  if (notificacion.tipo === 'GUARDIA_CERRADA_AUTOMATICAMENTE' || notificacion.tipo === 'GUARDIA_TURNO_EXCEDIDO') {
    return { icono: '⏰', mensaje: notificacion.mensaje };
  }
  if (notificacion.tipo === 'ALERTA_SISTEMA') {
    return { icono: 'ℹ️', mensaje: notificacion.mensaje };
  }
  if (notificacion.tipo === 'SOLICITUD_REPOSICION_NUEVA') {
    return { icono: '📋', mensaje: notificacion.mensaje };
  }
  if (notificacion.tipo === 'REPOSICION_ENTREGADA') {
    return { icono: '📦', mensaje: notificacion.mensaje };
  }
  if (notificacion.tipo === 'INCIDENTE_REASIGNADO') {
    return { icono: '🔄', mensaje: 'Tu incidente fue reasignado a otro móvil' };
  }
  if (notificacion.tipo === 'INCIDENTE_RECHAZADO' && rol === 'DES') {
    return { icono: '🚨', mensaje: notificacion.mensaje || 'Un enfermero rechazó tu incidente' };
  }
  return { icono: '🚑', mensaje: notificacion.mensaje };
}

function tituloAlerta(notificacion, rol) {
  if (notificacion.tipo === 'GUARDIA_CERRADA_AUTOMATICAMENTE') {
    return '⏰ GUARDIA CERRADA: TERMINÓ EL TURNO';
  }
  if (notificacion.tipo === 'GUARDIA_TURNO_EXCEDIDO') {
    return '⏰ TU TURNO TERMINÓ';
  }
  if (notificacion.tipo === 'ALERTA_SISTEMA') {
    return 'ℹ️ AVISO DEL SISTEMA';
  }
  if (notificacion.tipo === 'SOLICITUD_REPOSICION_NUEVA') {
    return '📋 NUEVA SOLICITUD DE REPOSICIÓN';
  }
  if (notificacion.tipo === 'REPOSICION_ENTREGADA') {
    return '📦 REPOSICIÓN REALIZADA';
  }
  if (rol === 'DES' && notificacion.tipo === 'INCIDENTE_RECHAZADO') {
    return '🚨 RECHAZO URGENTE';
  }
  if (notificacion.tipo === 'INCIDENTE_REASIGNADO') {
    return '⚠️ INCIDENTE REASIGNADO';
  }
  return '🚑 NUEVO INCIDENTE URGENTE';
}

export default function NotificationBell({ controlPendiente }) {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { notificaciones, noLeidas, marcarLeida } = useNotificaciones();
  const [abierto, setAbierto] = useState(false);
  // El menú y los avisos se dibujan en <body> (portal): dentro de la barra lateral quedarían
  // recortados, y en mobile el cajón usa transform, que desplaza a los elementos fixed.
  const botonRef = useRef(null);
  const [posicionMenu, setPosicionMenu] = useState({ top: 0, left: 0 });
  const alternarMenu = () => {
    if (!abierto && botonRef.current) {
      const rect = botonRef.current.getBoundingClientRect();
      const ancho = Math.min(288, window.innerWidth * 0.75);
      setPosicionMenu({
        top: rect.bottom + 8,
        left: Math.max(8, Math.min(rect.left, window.innerWidth - ancho - 8)),
      });
    }
    setAbierto(actual => !actual);
  };
  useEffect(() => {
    if (!abierto) return undefined;
    const cerrar = () => setAbierto(false);
    window.addEventListener('resize', cerrar);
    return () => window.removeEventListener('resize', cerrar);
  }, [abierto]);
  const [controlAlertaCerrada, setControlAlertaCerrada] = useState(false);
  // Alertas emergentes ya mostradas: se ocultan, pero la notificación sigue sin leer en la campana.
  const [descartadas, setDescartadas] = useState(leerDescartadas);
  const primeraNoLeida = notificaciones.find(notificacion => !notificacion.leida && !descartadas.includes(notificacion.id));
  const idAlerta = primeraNoLeida?.id;

  const descartar = (id) => {
    setDescartadas(actuales => {
      if (actuales.includes(id)) return actuales;
      const nuevas = [...actuales, id].slice(-200);
      try { sessionStorage.setItem(CLAVE_DESCARTADAS, JSON.stringify(nuevas)); } catch { /* sin almacenamiento */ }
      return nuevas;
    });
  };

  useEffect(() => {
    if (idAlerta === undefined) return undefined;
    const temporizador = setTimeout(() => descartar(idAlerta), DURACION_ALERTA_MS);
    return () => clearTimeout(temporizador);
  }, [idAlerta]);
  const totalAlertas = noLeidas + (controlPendiente ? 1 : 0);
  const mostrarAlertaControl = controlPendiente && !controlAlertaCerrada;

  useEffect(() => {
    if (!controlPendiente) {
      setControlAlertaCerrada(false);
      return undefined;
    }
    const temporizador = setTimeout(() => setControlAlertaCerrada(true), DURACION_ALERTA_MS);
    return () => clearTimeout(temporizador);
  }, [controlPendiente]);

  if (!['ENF', 'JEF', 'DES'].includes(user?.rol)) return null;

  const abrirNotificacion = async (notificacion) => {
    if (notificacion.tipo === 'CONTROL_MOVIL_PENDIENTE') {
      setAbierto(false);
      navigate('/control-movil');
      return;
    }
    try {
      if (!notificacion.leida) await marcarLeida(notificacion.id);
    } finally {
      setAbierto(false);
      if (notificacion.tipo === 'REPOSICION_ENTREGADA' && notificacion.solicitudId) {
        navigate('/inventario', { state: { solicitudId: notificacion.solicitudId } });
      } else if (notificacion.tipo === 'SOLICITUD_REPOSICION_NUEVA') {
        navigate('/solicitudes-reposicion');
      } else if (notificacion.tipo?.startsWith('GUARDIA_')) {
        navigate('/guardias');
      } else if (notificacion.tipo === 'ALERTA_SISTEMA') {
        // Aviso informativo: no lleva a ninguna pantalla.
      } else {
        navigate('/incidentes');
      }
    }
  };

  return (
    <>
      {(mostrarAlertaControl || primeraNoLeida) && createPortal(
        <div style={S.alertStack}>
      {mostrarAlertaControl && (
        <div role="status" style={{ ...S.alert, ...S.controlAlert }}>
          <button
            type="button"
            style={S.alertBody}
            onClick={() => { setControlAlertaCerrada(true); navigate('/control-movil'); }}
          >
            <span style={S.alertIcon} aria-hidden="true">✅</span>
            <span style={S.alertContent}>
              <strong>CONTROL DE MÓVIL PENDIENTE</strong>
              <span>Completá el control de la guardia activa.</span>
              <small>Ingresá para hacer el control</small>
            </span>
          </button>
          <button type="button" style={S.alertClose} onClick={() => setControlAlertaCerrada(true)} aria-label="Cerrar aviso">×</button>
        </div>
      )}
      {primeraNoLeida && (
        <div role="alert" style={S.alert}>
          <button
            type="button"
            style={S.alertBody}
            onClick={() => { descartar(primeraNoLeida.id); abrirNotificacion(primeraNoLeida); }}
          >
            <span style={S.alertIcon} aria-hidden="true">{contenidoNotificacion(primeraNoLeida, user.rol).icono}</span>
            <span style={S.alertContent}>
              <strong>{tituloAlerta(primeraNoLeida, user.rol)}</strong>
              <span>{contenidoNotificacion(primeraNoLeida, user.rol).mensaje}</span>
              <small>{primeraNoLeida.tipo === 'SOLICITUD_REPOSICION_NUEVA'
                ? 'Ingresá para ver los pedidos pendientes' : 'Ingresá para ver los detalles'}</small>
            </span>
          </button>
          <button type="button" style={S.alertClose} onClick={() => descartar(primeraNoLeida.id)} aria-label="Cerrar aviso">×</button>
        </div>
      )}

        </div>,
        document.body,
      )}

      <div style={S.wrapper}>
        <button
          type="button"
          ref={botonRef}
          onClick={alternarMenu}
          aria-expanded={abierto}
          style={{ ...S.bellButton, ...(totalAlertas > 0 ? S.bellActive : {}) }}
          title="Notificaciones"
          aria-label={`Notificaciones${totalAlertas ? `, ${totalAlertas} alertas` : ''}`}
        >
          <span aria-hidden="true">🔔</span>
          {totalAlertas > 0 && <span style={S.badge}>{totalAlertas > 99 ? '99+' : totalAlertas}</span>}
        </button>

        {abierto && createPortal(
          <div style={{ ...S.dropdown, top: posicionMenu.top, left: posicionMenu.left }}>
            <div style={S.dropdownHeader}>Notificaciones</div>
            {notificaciones.length === 0 && !controlPendiente ? (
              <div style={S.empty}>No tenés notificaciones nuevas.</div>
            ) : (
              <>
                {controlPendiente && (
                  <button
                    type="button"
                    onClick={() => abrirNotificacion({ tipo: 'CONTROL_MOVIL_PENDIENTE' })}
                    style={{ ...S.item, ...S.itemUnread }}
                  >
                    <span style={S.message}>✅ Control de móvil pendiente · Ir al control</span>
                    <span style={S.time}>Guardia activa</span>
                  </button>
                )}
                {notificaciones.map(notificacion => (
                  <button
                    type="button"
                    key={notificacion.id}
                    onClick={() => abrirNotificacion(notificacion)}
                    style={{ ...S.item, ...(notificacion.leida ? {} : S.itemUnread) }}
                  >
                    <span style={S.message}>
                      {contenidoNotificacion(notificacion, user.rol).icono} {contenidoNotificacion(notificacion, user.rol).mensaje}
                    </span>
                    <span style={S.time}>{tiempoRelativo(notificacion.fechaCreacion)}</span>
                  </button>
                ))}
              </>
            )}
          </div>,
          document.body,
        )}
      </div>
    </>
  );
}

const S = {
  // Avisos emergentes: abajo a la derecha, apilados, debajo de los modales (z-popover < z-modal).
  alertStack: {
    position: 'fixed',
    bottom: '1rem',
    right: '1rem',
    zIndex: 'var(--z-popover)',
    display: 'flex',
    flexDirection: 'column',
    gap: '0.6rem',
    alignItems: 'flex-end',
  },
  alert: {
    display: 'flex',
    alignItems: 'flex-start',
    gap: '0.25rem',
    width: 'min(28rem, calc(100vw - 2rem))',
    padding: '0.85rem 0.5rem 0.85rem 1rem',
    border: '3px solid var(--color-danger)',
    borderRadius: 'var(--radius-md)',
    background: '#fff5f5',
    color: 'var(--color-text-primary)',
    boxShadow: '0 12px 36px rgba(185, 31, 31, 0.42)',
    textAlign: 'left',
    animation: 'notificationPulse 1.8s ease-in-out 3',
  },
  alertBody: {
    display: 'flex',
    alignItems: 'center',
    gap: '0.75rem',
    flex: 1,
    minWidth: 0,
    padding: 0,
    border: 0,
    background: 'transparent',
    color: 'inherit',
    font: 'inherit',
    textAlign: 'left',
    cursor: 'pointer',
  },
  alertClose: {
    flexShrink: 0,
    width: '2rem',
    height: '2rem',
    border: 0,
    borderRadius: 'var(--radius-md)',
    background: 'transparent',
    color: 'var(--color-text-secondary)',
    fontSize: '1.4rem',
    lineHeight: 1,
    cursor: 'pointer',
  },
  controlAlert: {
    border: '3px solid var(--color-warning)',
    background: '#fff8e8',
    boxShadow: '0 12px 36px rgba(245, 158, 11, 0.25)',
    animation: 'sigemControlPulse 1.8s ease-in-out 3',
  },
  alertIcon: { fontSize: '1.65rem', flexShrink: 0 },
  alertContent: {
    display: 'flex',
    flexDirection: 'column',
    gap: '0.15rem',
    minWidth: 0,
  },
  wrapper: {
    position: 'relative',
    flexShrink: 0,
  },
  bellButton: {
    position: 'relative',
    display: 'grid',
    placeItems: 'center',
    width: '2.35rem',
    height: '2.35rem',
    margin: 0,
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-md)',
    background: 'var(--color-surface-alt)',
    color: 'var(--color-text-primary)',
    cursor: 'pointer',
    fontSize: '1.05rem',
  },
  bellActive: {
    border: '1px solid var(--color-danger)',
    background: '#fff5f5',
    animation: 'notificationPulse 1.8s ease-in-out 3',
  },
  badge: {
    position: 'absolute',
    top: '-0.35rem',
    right: '-0.45rem',
    minWidth: '1.2rem',
    height: '1.2rem',
    padding: '0 0.2rem',
    borderRadius: '50%',
    background: 'var(--color-danger)',
    color: 'var(--color-on-primary)',
    display: 'grid',
    placeItems: 'center',
    fontSize: '0.65rem',
    fontWeight: 800,
  },
  dropdown: {
    position: 'fixed',
    zIndex: 'var(--z-popover)',
    width: 'min(18rem, 75vw)',
    maxHeight: '22rem',
    overflowY: 'auto',
    background: 'var(--color-surface)',
    border: '1px solid var(--color-border)',
    borderRadius: 'var(--radius-md)',
    boxShadow: 'var(--shadow-lg)',
  },
  dropdownHeader: {
    padding: '0.8rem 0.9rem',
    borderBottom: '1px solid var(--color-border)',
    color: 'var(--color-text-primary)',
    fontWeight: 800,
    fontSize: '0.85rem',
  },
  item: {
    display: 'flex',
    flexDirection: 'column',
    alignItems: 'flex-start',
    gap: '0.25rem',
    width: '100%',
    padding: '0.75rem 0.9rem',
    border: 'none',
    borderBottom: '1px solid var(--color-border)',
    background: 'var(--color-surface)',
    color: 'var(--color-text-primary)',
    textAlign: 'left',
    cursor: 'pointer',
  },
  itemUnread: { background: 'var(--color-primary-soft)' },
  message: { fontSize: '0.8rem', lineHeight: 1.4 },
  time: { color: 'var(--color-text-muted)', fontSize: '0.7rem' },
  empty: { padding: '1rem 0.9rem', color: 'var(--color-text-secondary)', fontSize: '0.8rem' },
};