import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useControlMovilEstado } from '../context/ControlMovilEstadoContext';
import { guardiaService, incidenteService, inventarioService, movilService, usuarioService } from '../services/api';
import Sidebar from '../components/Sidebar';
import Icono from '../components/ui/Icono';
import { comoLista } from '../utils/listas';
import { etiquetaBaseMovil } from '../utils/moviles';
import { useGuardiaCentral } from '../context/GuardiaCentralContext';
import { ROL_LABELS, seccionesVisibles } from '../utils/navegacion';
import './Dashboard.css';

const INCIDENTE_CERRADO = ['FINALIZADO', 'CANCELADO', 'RECHAZADO'];

function saludo() {
  const hora = new Date().getHours();
  if (hora < 12) return 'Buen día';
  if (hora < 20) return 'Buenas tardes';
  return 'Buenas noches';
}

const fechaHoy = () => new Date().toLocaleDateString('es-AR', { weekday: 'long', day: 'numeric', month: 'long' });

const guardiaActiva = (guardias, tipo) => comoLista(guardias)
  .find((g) => g.estado === 'ACTIVA' && (!tipo || g.tipoGuardia === tipo));

/**
 * Indicadores del inicio según el rol. Cada uno pide un endpoint que el rol ya usa en su
 * pantalla; si falla, el indicador muestra "—" sin cortar el resto.
 */
const INDICADORES = {
  ENF: [
    {
      id: 'guardia', titulo: 'Mi guardia', icono: 'guardia', path: '/guardias',
      cargar: () => guardiaService.listar().then(({ data }) => {
        const g = guardiaActiva(data);
        return g
          ? { valor: g.movil ? etiquetaBaseMovil(g.movil) : 'Activa', detalle: `Turno ${g.turno || ''}`.trim(), tono: 'success', activa: true }
          : { valor: 'Sin guardia', detalle: 'Iniciala para operar el móvil', tono: 'warning' };
      }),
    },
    { id: 'control', titulo: 'Control del móvil', icono: 'control', path: '/control-movil', delContexto: true },
    {
      id: 'incidentes', titulo: 'Incidentes en curso', icono: 'sirena', path: '/incidentes',
      cargar: () => incidenteService.listarAsignados().then(({ data }) => {
        const n = comoLista(data).filter((i) => !INCIDENTE_CERRADO.includes(i.estado)).length;
        return { valor: n, detalle: n ? 'Asignados a tu móvil' : 'Sin incidentes asignados', tono: n ? 'danger' : 'neutral' };
      }),
    },
  ],
  JEF: [
    {
      id: 'guardia', titulo: 'Guardia central', icono: 'guardia', path: '/guardias',
      cargar: () => guardiaService.listar().then(({ data }) => (guardiaActiva(data, 'CENTRAL')
        ? { valor: 'Activa', detalle: 'Informes, depósito y reposiciones habilitados', tono: 'success' }
        : { valor: 'Inactiva', detalle: 'Iniciala para habilitar la gestión central', tono: 'warning' })),
    },
    {
      id: 'reposiciones', titulo: 'Reposiciones pendientes', icono: 'portapapeles', path: '/solicitudes-reposicion',
      requiereCentral: true,
      cargar: () => inventarioService.solicitudesPendientes().then(({ data }) => {
        const n = comoLista(data).length;
        return { valor: n, detalle: n ? 'Pedidos de móviles por entregar' : 'No hay pedidos pendientes', tono: n ? 'warning' : 'neutral' };
      }),
    },
  ],
  DES: [
    {
      id: 'guardia', titulo: 'Guardia de despacho', icono: 'guardia', path: '/guardias',
      cargar: () => guardiaService.listar().then(({ data }) => (guardiaActiva(data, 'DESPACHO')
        ? { valor: 'Activa', detalle: 'Podés registrar y gestionar incidentes', tono: 'success' }
        : { valor: 'Inactiva', detalle: 'Iniciala para registrar incidentes', tono: 'warning' })),
    },
    {
      id: 'curso', titulo: 'Incidentes en curso', icono: 'sirena', path: '/incidentes',
      cargar: () => incidenteService.listarSeguimiento().then(({ data }) => {
        const n = comoLista(data).filter((i) => !INCIDENTE_CERRADO.includes(i.estado)).length;
        return { valor: n, detalle: 'Pendientes o en atención', tono: n ? 'info' : 'neutral' };
      }),
    },
    {
      id: 'reasignar', titulo: 'Para reasignar', icono: 'alerta', path: '/incidentes',
      cargar: () => incidenteService.pendientesReasignacion().then(({ data }) => {
        const n = comoLista(data).length;
        return { valor: n, detalle: n ? 'Rechazados o devueltos por fin de turno' : 'Nada por reasignar', tono: n ? 'danger' : 'neutral' };
      }),
    },
  ],
  ADM: [
    {
      id: 'moviles', titulo: 'Móviles operativos', icono: 'ambulancia', path: '/moviles',
      cargar: () => movilService.listar().then(({ data }) => {
        const lista = comoLista(data);
        const operativos = lista.filter((m) => (m.estadoMovil || m.estado) === 'OPERATIVO').length;
        return { valor: `${operativos}/${lista.length}`, detalle: 'Del total de la flota', tono: operativos < lista.length ? 'warning' : 'success' };
      }),
    },
    {
      id: 'reposiciones', titulo: 'Reposiciones pendientes', icono: 'portapapeles', path: '/solicitudes-reposicion',
      cargar: () => inventarioService.solicitudesPendientes().then(({ data }) => {
        const n = comoLista(data).length;
        return { valor: n, detalle: n ? 'Pedidos de móviles por entregar' : 'No hay pedidos pendientes', tono: n ? 'warning' : 'neutral' };
      }),
    },
    {
      id: 'usuarios', titulo: 'Usuarios', icono: 'usuarios', path: '/usuarios',
      cargar: () => usuarioService.listar().then(({ data }) => {
        const lista = comoLista(data);
        const inactivos = lista.filter((u) => u.activo === false).length;
        return { valor: lista.length, detalle: inactivos ? `${inactivos} inactivos` : 'Todos activos', tono: 'neutral' };
      }),
    },
  ],
  DIR: [],
};

function Indicador({ titulo, icono, path, estado }) {
  const { cargando, valor, detalle, tono = 'neutral' } = estado || { cargando: true };
  return (
    <Link to={path} className={`inicio-indicador inicio-indicador--${tono}`}>
      <span className="inicio-indicador__icono"><Icono nombre={icono} /></span>
      <span className="inicio-indicador__cuerpo">
        <span className="inicio-indicador__titulo">{titulo}</span>
        {cargando
          ? <span className="inicio-indicador__valor ui-skeleton__bar" style={{ width: '4rem', height: '1.6rem' }} aria-label="Cargando" />
          : <span className="inicio-indicador__valor num">{valor ?? '—'}</span>}
        {!cargando && detalle && <span className="inicio-indicador__detalle">{detalle}</span>}
      </span>
      <Icono nombre="flecha" tamano={18} className="inicio-indicador__flecha" />
    </Link>
  );
}

export default function Dashboard() {
  const { user } = useAuth();
  const { controlPendiente } = useControlMovilEstado();
  const indicadores = INDICADORES[user?.rol] || [];
  const [estados, setEstados] = useState({});
  const { guardiaCentral } = useGuardiaCentral();

  const cargarIndicadores = (lista) => {
    let vigente = true;
    const guardar = (id, resultado) => { if (vigente) setEstados((prev) => ({ ...prev, [id]: resultado })); };
    lista.forEach((indicador) => indicador.cargar()
      .then((resultado) => guardar(indicador.id, resultado))
      .catch(() => guardar(indicador.id, { valor: '—', detalle: 'No disponible' })));
    return () => { vigente = false; };
  };

  // Los indicadores dependen solo del rol
  useEffect(() => cargarIndicadores(indicadores.filter((i) => i.cargar && !i.requiereCentral)),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [user?.rol]);

  // Lo de gestión central solo responde con la guardia central activa
  useEffect(() => (guardiaCentral ? cargarIndicadores(indicadores.filter((i) => i.requiereCentral)) : undefined),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [user?.rol, guardiaCentral]);

  const estadoDe = (indicador) => (indicador.requiereCentral && guardiaCentral === false
    ? { valor: '—', detalle: 'Requiere guardia central activa', tono: 'neutral' }
    : estados[indicador.id]);

  // El control solo tiene sentido con guardia activa: sin ella no se muestra "Al día"
  const guardiaEnf = estados.guardia;
  let estadoControl;
  if (controlPendiente) estadoControl = { valor: 'Pendiente', detalle: 'Completalo antes de operar', tono: 'warning' };
  else if (!guardiaEnf) estadoControl = { cargando: true };
  else if (!guardiaEnf.activa) estadoControl = { valor: '—', detalle: 'Sin guardia activa', tono: 'neutral' };
  else estadoControl = { valor: 'Al día', detalle: 'Sin controles pendientes', tono: 'success' };

  const accesos = seccionesVisibles(user?.rol, guardiaCentral).filter((s) => s.path !== '/dashboard');

  return (
    <div className="sigem-pagina">
      <Sidebar />
      <main className="sigem-main inicio">
        <header className="inicio-encabezado">
          <div>
            <p className="inicio-encabezado__fecha">{fechaHoy()}</p>
            <h1>{saludo()}, {user?.nombre}</h1>
            <p className="inicio-encabezado__rol">{ROL_LABELS[user?.rol] || user?.rol}</p>
          </div>
          <Link to="/perfil" className="ui-btn ui-btn--secondary ui-btn--sm">
            <Icono nombre="usuarios" tamano={16} /> Mi perfil
          </Link>
        </header>

        {indicadores.length > 0 && (
          <section aria-label="Resumen" className="inicio-indicadores">
            {indicadores.map((indicador) => (
              <Indicador
                key={indicador.id}
                {...indicador}
                estado={indicador.delContexto ? estadoControl : estadoDe(indicador)}
              />
            ))}
          </section>
        )}

        <section aria-labelledby="inicio-accesos" className="inicio-seccion">
          <h2 id="inicio-accesos" className="inicio-seccion__titulo">Accesos rápidos</h2>
          <div className="inicio-accesos">
            {accesos.map((seccion) => (
              <Link key={seccion.path} to={seccion.path} className="inicio-acceso">
                <span className="inicio-acceso__icono"><Icono nombre={seccion.icon} /></span>
                <span className="inicio-acceso__texto">
                  <strong>{seccion.label}</strong>
                  {seccion.desc && <span>{seccion.desc}</span>}
                </span>
              </Link>
            ))}
          </div>
          {user?.rol === 'JEF' && guardiaCentral === false && (
            <p className="inicio-nota">
              <Icono nombre="info" tamano={16} />
              Informes, reposiciones, solicitud interna y depósito aparecen al iniciar tu guardia central.
            </p>
          )}
        </section>
      </main>
    </div>
  );
}
