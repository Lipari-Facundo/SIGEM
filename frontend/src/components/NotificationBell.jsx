import { useEffect, useRef, useState, useCallback } from 'react';
import { createPortal } from 'react-dom';
import { useNavigate } from 'react-router-dom';
import useNotificaciones from '../hooks/useNotificaciones';
import { useAuth } from '../context/AuthContext';
import { fechaServidor } from '../utils/fechas';
import Icono from './ui/Icono';
import './NotificationBell.css';

const CLAVE_ALERTA_CONTROL = 'sigem.alertaControlCerrada';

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

function tiempoRelativo(fecha) {
  const segundos = Math.max(0, Math.floor((Date.now() - fechaServidor(fecha).getTime()) / 1000));
  if (segundos < 60) return 'Hace unos segundos';
  const minutos = Math.floor(segundos / 60);
  if (minutos < 60) return `Hace ${minutos} min`;
  const horas = Math.floor(minutos / 60);
  if (horas < 24) return `Hace ${horas} h`;
  return `Hace ${Math.floor(horas / 24)} d`;
}

/** Ícono, tono (urgente / aviso / info) y texto de cada tipo de notificación. */
function contenidoNotificacion(notificacion, rol) {
  switch (notificacion.tipo) {
    case 'GUARDIA_CERRADA_AUTOMATICAMENTE':
      return { icono: 'reloj', tono: 'aviso', titulo: 'Guardia cerrada: terminó el turno', mensaje: notificacion.mensaje };
    case 'GUARDIA_TURNO_EXCEDIDO':
      return { icono: 'reloj', tono: 'aviso', titulo: 'Tu turno terminó', mensaje: notificacion.mensaje };
    case 'ALERTA_SISTEMA':
      return { icono: 'info', tono: 'info', titulo: 'Aviso del sistema', mensaje: notificacion.mensaje };
    case 'SOLICITUD_REPOSICION_NUEVA':
      return { icono: 'portapapeles', tono: 'info', titulo: 'Nueva solicitud de reposición', mensaje: notificacion.mensaje };
    case 'REPOSICION_ENTREGADA':
      return { icono: 'caja', tono: 'info', titulo: 'Reposición realizada', mensaje: notificacion.mensaje };
    case 'REPOSICION_RECHAZADA':
      return { icono: 'caja', tono: 'aviso', titulo: 'Reposición rechazada', mensaje: notificacion.mensaje };
    case 'INCIDENTE_MODIFICADO':
      return { icono: 'alerta', tono: 'aviso', titulo: 'Incidente modificado', mensaje: notificacion.mensaje };
    case 'INCIDENTE_CANCELADO':
      return { icono: 'alerta', tono: 'aviso', titulo: 'Incidente cancelado', mensaje: notificacion.mensaje };
    case 'INCIDENTE_ACEPTADO':
      return { icono: 'ambulancia', tono: 'info', titulo: 'Incidente aceptado', mensaje: notificacion.mensaje };
    case 'INCIDENTE_LLEGADA':
      return { icono: 'ambulancia', tono: 'info', titulo: 'Llegada al lugar', mensaje: notificacion.mensaje };
    case 'INCIDENTE_FINALIZADO':
      return { icono: 'ambulancia', tono: 'info', titulo: 'Incidente finalizado', mensaje: notificacion.mensaje };
    case 'INCIDENTE_REASIGNADO':
      return { icono: 'alerta', tono: 'aviso', titulo: 'Incidente reasignado', mensaje: notificacion.mensaje || 'Tu incidente fue reasignado a otro móvil' };
    case 'INCIDENTE_DEVUELTO_FIN_TURNO':
      return { icono: 'reloj', tono: 'urgente', titulo: 'Incidente para reasignar', mensaje: notificacion.mensaje };
    case 'INCIDENTE_RECHAZADO':
      if (rol === 'DES') {
        return { icono: 'sirena', tono: 'urgente', titulo: 'Rechazo urgente', mensaje: notificacion.mensaje || 'Un enfermero rechazó tu incidente' };
      }
      break;
    default:
      break;
  }
  return { icono: 'ambulancia', tono: 'urgente', titulo: 'Nuevo incidente urgente', mensaje: notificacion.mensaje };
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
  const menuRef = useRef(null);
  useEffect(() => {
    if (!abierto) return undefined;
    const cerrar = () => setAbierto(false);
    const alTeclear = (e) => {
      if (e.key === 'Escape') { setAbierto(false); botonRef.current?.focus(); }
    };
    const alTocarAfuera = (e) => {
      if (!menuRef.current?.contains(e.target) && !botonRef.current?.contains(e.target)) setAbierto(false);
    };
    window.addEventListener('resize', cerrar);
    document.addEventListener('keydown', alTeclear);
    document.addEventListener('pointerdown', alTocarAfuera);
    return () => {
      window.removeEventListener('resize', cerrar);
      document.removeEventListener('keydown', alTeclear);
      document.removeEventListener('pointerdown', alTocarAfuera);
    };
  }, [abierto]);
  // Se guarda en la sesión: la campana se vuelve a montar al cambiar de pantalla o al cruzar
  // los 900 px (pasa de la barra lateral a la superior) y el aviso no debe reaparecer.
  const [controlAlertaCerrada, setEstadoAlertaCerrada] = useState(() => sessionStorage.getItem(CLAVE_ALERTA_CONTROL) === '1');
  const setControlAlertaCerrada = useCallback((cerrada) => {
    if (cerrada) sessionStorage.setItem(CLAVE_ALERTA_CONTROL, '1');
    else sessionStorage.removeItem(CLAVE_ALERTA_CONTROL);
    setEstadoAlertaCerrada(cerrada);
  }, []);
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
  }, [controlPendiente, setControlAlertaCerrada]);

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
      if ((notificacion.tipo === 'REPOSICION_ENTREGADA' || notificacion.tipo === 'REPOSICION_RECHAZADA') && notificacion.solicitudId) {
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

  const alerta = primeraNoLeida ? contenidoNotificacion(primeraNoLeida, user.rol) : null;

  return (
    <>
      {(mostrarAlertaControl || primeraNoLeida) && createPortal(
        <div className="sigem-avisos">
          {mostrarAlertaControl && (
            <div role="status" className="sigem-aviso sigem-aviso--aviso">
              <button
                type="button"
                className="sigem-aviso__cuerpo"
                onClick={() => { setControlAlertaCerrada(true); navigate('/control-movil'); }}
              >
                <span className="sigem-aviso__icono"><Icono nombre="control" /></span>
                <span className="sigem-aviso__texto">
                  <strong>Control de móvil pendiente</strong>
                  <span>Completá el control de la guardia activa.</span>
                  <small>Tocá para ir al control <Icono nombre="flecha" tamano={14} /></small>
                </span>
              </button>
              <button type="button" className="sigem-aviso__cerrar" onClick={() => setControlAlertaCerrada(true)} aria-label="Cerrar aviso">
                <Icono nombre="cerrar" tamano={18} />
              </button>
            </div>
          )}
          {primeraNoLeida && (
            <div role="alert" className={`sigem-aviso sigem-aviso--${alerta.tono}`}>
              <button
                type="button"
                className="sigem-aviso__cuerpo"
                onClick={() => { descartar(primeraNoLeida.id); abrirNotificacion(primeraNoLeida); }}
              >
                <span className="sigem-aviso__icono"><Icono nombre={alerta.icono} /></span>
                <span className="sigem-aviso__texto">
                  <strong>{alerta.titulo}</strong>
                  <span>{alerta.mensaje}</span>
                  <small>
                    {primeraNoLeida.tipo === 'SOLICITUD_REPOSICION_NUEVA' ? 'Tocá para ver los pedidos pendientes' : 'Tocá para ver los detalles'}
                    {' '}<Icono nombre="flecha" tamano={14} />
                  </small>
                </span>
              </button>
              <button type="button" className="sigem-aviso__cerrar" onClick={() => descartar(primeraNoLeida.id)} aria-label="Cerrar aviso">
                <Icono nombre="cerrar" tamano={18} />
              </button>
            </div>
          )}
        </div>,
        document.body,
      )}

      <div className="sigem-campana">
        <button
          type="button"
          ref={botonRef}
          onClick={alternarMenu}
          aria-expanded={abierto}
          aria-haspopup="true"
          className={`sigem-campana__boton${totalAlertas > 0 ? ' is-alerta' : ''}`}
          title="Notificaciones"
          aria-label={`Notificaciones${totalAlertas ? `, ${totalAlertas} sin leer` : ''}`}
        >
          <Icono nombre="campana" />
          {totalAlertas > 0 && <span className="sigem-campana__contador" aria-hidden="true">{totalAlertas > 99 ? '99+' : totalAlertas}</span>}
        </button>

        {abierto && createPortal(
          <div ref={menuRef} className="sigem-notif-menu" style={{ top: posicionMenu.top, left: posicionMenu.left }}>
            <div className="sigem-notif-menu__titulo">
              Notificaciones
              {totalAlertas > 0 && <span className="ui-badge ui-badge--danger">{totalAlertas} sin leer</span>}
            </div>
            {notificaciones.length === 0 && !controlPendiente ? (
              <div className="sigem-notif-menu__vacio">No tenés notificaciones nuevas.</div>
            ) : (
              <>
                {controlPendiente && (
                  <button
                    type="button"
                    onClick={() => abrirNotificacion({ tipo: 'CONTROL_MOVIL_PENDIENTE' })}
                    className="sigem-notif-item is-no-leida"
                  >
                    <span className="sigem-notif-item__icono sigem-notif-item__icono--aviso"><Icono nombre="control" tamano={18} /></span>
                    <span className="sigem-notif-item__texto">
                      <span className="sigem-notif-item__mensaje">Control de móvil pendiente · Ir al control</span>
                      <span className="sigem-notif-item__hora">Guardia activa</span>
                    </span>
                  </button>
                )}
                {notificaciones.map(notificacion => {
                  const contenido = contenidoNotificacion(notificacion, user.rol);
                  return (
                    <button
                      type="button"
                      key={notificacion.id}
                      onClick={() => abrirNotificacion(notificacion)}
                      className={`sigem-notif-item${notificacion.leida ? '' : ' is-no-leida'}`}
                    >
                      <span className={`sigem-notif-item__icono sigem-notif-item__icono--${contenido.tono}`}><Icono nombre={contenido.icono} tamano={18} /></span>
                      <span className="sigem-notif-item__texto">
                        <span className="sigem-notif-item__mensaje">{contenido.mensaje}</span>
                        <span className="sigem-notif-item__hora">{tiempoRelativo(notificacion.fechaCreacion)}</span>
                      </span>
                    </button>
                  );
                })}
              </>
            )}
          </div>,
          document.body,
        )}
      </div>
    </>
  );
}
