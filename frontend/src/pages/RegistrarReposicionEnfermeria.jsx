import { useCallback, useEffect, useMemo, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import Sidebar from '../components/Sidebar';
import Button from '../components/ui/Button';
import { reposicionInternaService } from '../services/api';
import { useAuth } from '../context/AuthContext';
import './RegistrarReposicionEnfermeria.css';
import { fechaServidor } from '../utils/fechas';
import useMensajeTemporal from '../hooks/useMensajeTemporal';
import SolicitudInternaModal, { ESTADOS_REABASTECIBLES, ESTADO_BADGE_CLASSES, PRIORIDAD_BADGE_CLASSES, etiquetaEnum } from './SolicitudInternaModal';
import Modal from '../components/ui/Modal';
import { etiquetaEstado } from '../utils/estados';
import jsPDF from 'jspdf';
import autoTable from 'jspdf-autotable';
import { ESTILOS_TABLA, encabezadoInforme, nombreArchivo, pieInforme, tituloSeccion } from '../utils/pdf';
import EncabezadoSeccion from '../components/ui/EncabezadoSeccion';
import useEnVivo from '../hooks/useEnVivo';

const PRIORIDADES = [
  { value: 'URGENTE', label: 'Urgente' },
  { value: 'NORMAL', label: 'Normal' },
  { value: 'PROGRAMADA', label: 'Programada' },
];


const parseRequestDate = (value) => {
  if (!value) return null;
  const isoDate = typeof value === 'string'
    && !/(Z|[+-]\d{2}:\d{2})$/i.test(value)
    ? `${value}Z`
    : value;
  const date = new Date(isoDate);
  return Number.isNaN(date.getTime()) ? null : date;
};

const getRequestTimestamp = (request) => {
  if (Number.isFinite(request.fechaEmisionEpochMillis)) {
    return request.fechaEmisionEpochMillis;
  }
  return parseRequestDate(request.fechaEmision || request.fecha)?.getTime() ?? null;
};

const ESTADOS_FILTRO = ['PENDIENTE', 'EN_PROCESO', 'PARCIAL', 'COMPLETADA', 'RECHAZADA', 'CANCELADA'];
const FILTROS_VACIOS = { desde: '', hasta: '', solicitante: '', estado: '', prioridad: '' };

const fechaLocalIso = (timestamp) => {
  const fecha = new Date(timestamp);
  const mes = String(fecha.getMonth() + 1).padStart(2, '0');
  const dia = String(fecha.getDate()).padStart(2, '0');
  return `${fecha.getFullYear()}-${mes}-${dia}`;
};

function filtrarHistorial(solicitudes, filtros) {
  const texto = filtros.solicitante.trim().toLocaleLowerCase('es-AR');
  return solicitudes.filter((request) => {
    const timestamp = getRequestTimestamp(request);
    const dia = timestamp !== null ? fechaLocalIso(timestamp) : '';
    const solicitante = (request.solicitanteNombre || request.enfermeroNombre || '').toLocaleLowerCase('es-AR');
    return (!filtros.desde || (dia && dia >= filtros.desde))
      && (!filtros.hasta || (dia && dia <= filtros.hasta))
      && (!texto || solicitante.includes(texto))
      && (!filtros.estado || request.estado === filtros.estado)
      && (!filtros.prioridad || request.prioridad === filtros.prioridad);
  });
}

export default function RegistrarReposicionEnfermeria() {
  const { user } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  // El administrador audita: ve activas y archivadas, sin crear, editar ni archivar.
  const esAdmin = user?.rol === 'ADM';
  const [filtros, setFiltros] = useState(FILTROS_VACIOS);
  const [catalogo, setCatalogo] = useState([]);
  const [busqueda, setBusqueda] = useState('');
  const [insumoSeleccionado, setInsumoSeleccionado] = useState('');
  const [items, setItems] = useState([]);
  const [prioridad, setPrioridad] = useState('NORMAL');
  const [observaciones, setObservaciones] = useState('');
  const [cargando, setCargando] = useState(true);
  const [guardando, setGuardando] = useState(false);
  const [descargando, setDescargando] = useState(false);
  const [error, setError] = useState('');
  const [solicitud, setSolicitud] = useState(null);
  const [historial, setHistorial] = useState([]);
  const [cargandoHistorial, setCargandoHistorial] = useState(true);
  const [reloj, setReloj] = useState(Date.now());
  const [solicitudEditando, setSolicitudEditando] = useState(null);
  const [prioridadEdicion, setPrioridadEdicion] = useState('NORMAL');
  const [itemsEdicion, setItemsEdicion] = useState([]);
  const [guardandoEdicion, setGuardandoEdicion] = useState(false);
  const [descargandoId, setDescargandoId] = useState(null);
  const [errorEdicion, setErrorEdicion] = useState('');
  const [mostrarArchivadas, setMostrarArchivadas] = useState(false);
  const [solicitudesArchivadas, setSolicitudesArchivadas] = useState([]);
  const [cargandoArchivadas, setCargandoArchivadas] = useState(false);
  const [errorArchivadas, setErrorArchivadas] = useState('');
  const [actualizandoArchivoId, setActualizandoArchivoId] = useState(null);
  const [modalSolicitud, setModalSolicitud] = useState(null); // { id, modo: 'detalle' | 'reabastecer' }
  const [mensajeExito, setMensajeExito] = useMensajeTemporal(5000);

  useEffect(() => {
    let vigente = true;
    if (esAdmin) {
      setCargando(false);
      return () => { vigente = false; };
    }
    reposicionInternaService.catalogo()
      .then(({ data }) => {
        if (!vigente) return;
        const lista = Array.isArray(data) ? data : [];
        setCatalogo(lista);
        // Viene de la alerta de stock bajo del depósito: precarga los insumos con la cantidad sugerida.
        const sugeridos = Array.isArray(location.state?.sugeridos) ? location.state.sugeridos : [];
        if (sugeridos.length > 0) {
          const precargados = sugeridos
            .map((sugerido) => {
              const insumo = lista.find((item) => item.insumoId === sugerido.insumoId);
              return insumo ? { ...insumo, cantidadSolicitada: String(Math.max(1, sugerido.cantidad || 1)) } : null;
            })
            .filter(Boolean);
          if (precargados.length > 0) {
            setItems(precargados);
            if (sugeridos.some((sugerido) => sugerido.sinStock)) setPrioridad('URGENTE');
            setMensajeExito(`Se cargaron ${precargados.length} insumos con stock bajo. Revisá las cantidades y enviá la solicitud.`);
          }
          // Se limpia el estado de navegación para no volver a precargar al recargar la página.
          navigate(location.pathname, { replace: true, state: null });
        }
      })
      .catch((exception) => {
        if (vigente) setError(exception.response?.data?.message || 'No se pudo cargar el catálogo autorizado.');
      })
      .finally(() => {
        if (vigente) setCargando(false);
      });

    return () => { vigente = false; };
  }, [esAdmin]);

  const cargarHistorial = useCallback(async ({ silencioso } = {}) => {
    if (!silencioso) setCargandoHistorial(true);
    try {
      const { data } = esAdmin
        ? await reposicionInternaService.historialCompleto()
        : await reposicionInternaService.historial();
      setHistorial(Array.isArray(data) ? data : []);
      setError('');
    } catch (exception) {
      setError(exception.response?.data?.message || 'No se pudo cargar el historial.');
    } finally {
      setCargandoHistorial(false);
    }
  }, [esAdmin]);
  // Tiempo real: recarga cuando otro rol cambia estos datos, sin refrescar la página.
  useEnVivo(['inventario', 'deposito-central'], () => { cargarHistorial({ silencioso: true }); });

  const cargarArchivadas = useCallback(async () => {
    setCargandoArchivadas(true);
    setErrorArchivadas('');
    try {
      const { data } = await reposicionInternaService.archivadas();
      setSolicitudesArchivadas(Array.isArray(data) ? data : []);
    } catch (exception) {
      setErrorArchivadas(exception.response?.data?.message || 'No se pudieron cargar las solicitudes archivadas.');
    } finally {
      setCargandoArchivadas(false);
    }
  }, []);

  useEffect(() => {
    cargarHistorial();
  }, [cargarHistorial]);

  useEffect(() => {
    const timer = window.setInterval(() => setReloj(Date.now()), 15000);
    return () => window.clearInterval(timer);
  }, []);

  const resultados = useMemo(() => {
    const termino = busqueda.trim().toLocaleLowerCase('es');
    return catalogo.filter((insumo) => {
      const disponible = !items.some((item) => item.insumoId === insumo.insumoId);
      const coincide = !termino
        || `${insumo.nombre} ${insumo.categoria} ${insumo.unidadMedida || ''}`
          .toLocaleLowerCase('es')
          .includes(termino);
      return disponible && coincide;
    });
  }, [busqueda, catalogo, items]);

  const agregarInsumo = () => {
    const insumo = catalogo.find((item) => String(item.insumoId) === insumoSeleccionado);
    if (!insumo) {
      setError('Seleccioná un insumo del catálogo del depósito central.');
      return;
    }

    setItems((anteriores) => [...anteriores, { ...insumo, cantidadSolicitada: '1' }]);
    setInsumoSeleccionado('');
    setBusqueda('');
    setError('');
  };

  const actualizarCantidad = (insumoId, value) => {
    setItems((anteriores) => anteriores.map((item) => (
      item.insumoId === insumoId ? { ...item, cantidadSolicitada: value } : item
    )));
  };

  const quitarInsumo = (insumoId) => {
    setItems((anteriores) => anteriores.filter((item) => item.insumoId !== insumoId));
  };

  const crearSolicitud = async (event) => {
    event.preventDefault();
    if (items.length === 0) {
      setError('Agregá al menos un insumo a la solicitud.');
      return;
    }
    if (items.some((item) => !Number.isInteger(Number(item.cantidadSolicitada))
      || Number(item.cantidadSolicitada) < 1)) {
      setError('Todas las cantidades deben ser números enteros mayores a cero.');
      return;
    }

    setGuardando(true);
    setError('');
    try {
      const { data } = await reposicionInternaService.crear({
        prioridad,
        observaciones: observaciones.trim() || null,
        items: items.map(({ insumoId, cantidadSolicitada }) => ({
          insumoId,
          cantidad: Number(cantidadSolicitada),
        })),
      });
      setSolicitud(data);
      setHistorial((anteriores) => [
        data,
        ...anteriores.filter((request) => request.id !== data.id),
      ].sort((a, b) => (
        (getRequestTimestamp(b) || 0) - (getRequestTimestamp(a) || 0)
      )));
      setItems([]);
      setObservaciones('');
    } catch (exception) {
      setError(exception.response?.data?.message || 'No se pudo registrar la solicitud.');
    } finally {
      setGuardando(false);
    }
  };

  // PDF con el formato común de SIGEM (logo y franjas). Si la solicitud no trae sus ítems,
  // se usa el PDF que arma el servidor.
  const descargarPdf = async (pedido) => {
    if (!pedido?.id) return;
    if (!Array.isArray(pedido.items)) {
      await descargarPdfServidor(pedido.id);
      return;
    }
    const doc = new jsPDF({ orientation: 'portrait', unit: 'mm', format: 'a4' });
    const fecha = pedido.fechaEmision || pedido.fecha;
    let y = encabezadoInforme(doc, `Solicitud interna #${pedido.id}`, [
      ['Solicitante', pedido.solicitanteNombre || pedido.enfermeroNombre],
      ['Fecha y hora', fecha ? fechaServidor(fecha).toLocaleString('es-AR', { dateStyle: 'short', timeStyle: 'short' }) : ''],
      ['Prioridad', etiquetaEnum(pedido.prioridad)],
      ['Estado', etiquetaEstado(pedido.estado)],
      ['Observaciones', pedido.observaciones],
    ]);
    y = tituloSeccion(doc, `Insumos solicitados (${pedido.items.length})`, y);
    autoTable(doc, {
      ...ESTILOS_TABLA,
      startY: y,
      head: [['Insumo', 'Categoría', 'Cantidad']],
      body: pedido.items.map((item) => [item.insumoNombre || '—', etiquetaEnum(item.categoria), item.cantidadSolicitada ?? '—']),
      columnStyles: { 2: { halign: 'right' } },
      margin: { left: 14, right: 14, bottom: 20 },
    });
    pieInforme(doc, user ? `${user.nombre || ''} ${user.apellido || ''}`.trim() || user.username : '');
    doc.save(nombreArchivo(`Solicitud_interna_${pedido.id}`));
  };

  const descargarPdfServidor = async (solicitudId) => {
    setDescargandoId(solicitudId);
    setDescargando(true);
    setError('');
    try {
      const response = await reposicionInternaService.exportarPdf(solicitudId);
      const url = URL.createObjectURL(response.data);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = `solicitud-interna-${solicitudId}.pdf`;
      document.body.appendChild(anchor);
      anchor.click();
      anchor.remove();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (exception) {
      setError(exception.response?.data?.message || 'No se pudo descargar el PDF.');
    } finally {
      setDescargando(false);
      setDescargandoId(null);
    }
  };


  const abrirEdicion = (request) => {
    setSolicitudEditando(request);
    setPrioridadEdicion(request.prioridad || 'NORMAL');
    setItemsEdicion((request.items || []).map((item) => ({
      insumoId: item.insumoId,
      insumoNombre: item.insumoNombre,
      cantidadSolicitada: String(item.cantidadSolicitada ?? ''),
    })));
    setErrorEdicion('');
  };

  const actualizarCantidadEdicion = (insumoId, value) => {
    setItemsEdicion((actuales) => actuales.map((item) => (
      item.insumoId === insumoId ? { ...item, cantidadSolicitada: value } : item
    )));
  };

  const guardarEdicion = async (event) => {
    event.preventDefault();
    if (!solicitudEditando) return;
    if (itemsEdicion.length === 0 || itemsEdicion.some((item) => (
      !Number.isInteger(Number(item.cantidadSolicitada)) || Number(item.cantidadSolicitada) < 1
    ))) {
      setErrorEdicion('Todas las cantidades deben ser números enteros mayores a cero.');
      return;
    }

    setGuardandoEdicion(true);
    setErrorEdicion('');
    try {
      const { data } = await reposicionInternaService.actualizar(solicitudEditando.id, {
        prioridad: prioridadEdicion,
        items: itemsEdicion.map(({ insumoId, cantidadSolicitada }) => ({
          insumoId,
          cantidad: Number(cantidadSolicitada),
        })),
      });
      setHistorial((anteriores) => anteriores.map((request) => (
        request.id === data.id ? data : request
      )));
      if (solicitud?.id === data.id) setSolicitud(data);
      setSolicitudEditando(null);
      await cargarHistorial();
    } catch (exception) {
      setErrorEdicion(exception.response?.data?.message
        || 'No se pudo modificar la solicitud.');
    } finally {
      setGuardandoEdicion(false);
    }
  };

  const estaEnVentanaDeEdicion = (request) => {
    const emitidaEn = getRequestTimestamp(request) ?? Number.NaN;
    return Number.isFinite(emitidaEn)
      && reloj - emitidaEn <= 10 * 60 * 1000
      && reloj >= emitidaEn
      && request.estado === 'PENDIENTE';
  };

  const alternarArchivo = async (request, archivedList = false) => {
    setActualizandoArchivoId(request.id);
    setErrorArchivadas('');
    setError('');
    try {
      const { data } = await reposicionInternaService.alternarArchivo(request.id);
      if (data.archivado) {
        setHistorial((current) => current.filter((entry) => entry.id !== request.id));
        setSolicitudesArchivadas((current) => [
          data,
          ...current.filter((entry) => entry.id !== request.id),
        ].sort((a, b) => (getRequestTimestamp(b) || 0) - (getRequestTimestamp(a) || 0)));
        setMensajeExito('Solicitud archivada. La encontrás en "Ver archivadas".');
      } else {
        setSolicitudesArchivadas((current) => current.filter((entry) => entry.id !== request.id));
        await cargarHistorial();
        setMensajeExito('Solicitud desarchivada. Volvió al historial.');
      }
    } catch (exception) {
      console.error('Error al alternar el archivo de la solicitud:', exception);
      const responseData = exception.response?.data;
      const message = responseData?.message
        || responseData?.error
        || (exception.response
          ? `El servidor rechazó la operación (HTTP ${exception.response.status}).`
          : 'No se pudo conectar con el servidor para actualizar el archivo.');
      if (archivedList) setErrorArchivadas(message);
      else setError(message);
    } finally {
      setActualizandoArchivoId(null);
    }
  };

  const abrirArchivadas = async () => {
    setMostrarArchivadas(true);
    await cargarArchivadas();
  };

  const historialVisible = esAdmin ? filtrarHistorial(historial, filtros) : historial;

  return (
    <div className="internal-requisition-page">
      <Sidebar />
      <main className="internal-requisition-main">
        <EncabezadoSeccion
          antetitulo="Depósito central · Enfermería"
          titulo={esAdmin ? 'Solicitudes internas' : 'Solicitud interna de reposición'}
          descripcion={esAdmin
            ? 'Registro de auditoría de todas las solicitudes internas, incluidas las archivadas.'
            : 'Seleccioná los insumos autorizados para solicitar reposición del área.'}
        />

        {error && <div className="internal-requisition-alert is-error" role="alert">{error}</div>}
        {mensajeExito && <div className="internal-requisition-alert is-success" role="status">{mensajeExito}</div>}
        {solicitud && (
          <div className="internal-requisition-alert is-success" role="status" aria-live="polite">
            <div>
              <strong>Solicitud #{solicitud.id} registrada correctamente.</strong>
              <span>
                {solicitud.solicitanteNombre || 'Solicitante autenticado'}
                {solicitud.fechaEmision
                  ? ` · ${fechaServidor(solicitud.fechaEmision).toLocaleString('es-AR')}`
                  : ' · Fecha registrada automáticamente'}
              </span>
            </div>
            <Button type="button" disabled={descargando} onClick={() => descargarPdf(solicitud)}>
              {descargando ? 'Preparando PDF…' : 'Descargar PDF'}
            </Button>
          </div>
        )}

        {!esAdmin && (
        <form className="internal-requisition-card" onSubmit={crearSolicitud}>
          <section className="internal-requisition-catalog" aria-labelledby="internal-catalog-title">
            <div className="internal-requisition-section-heading">
              <div>
                <h2 id="internal-catalog-title">Catálogo de insumos</h2>
                <p>Solo se muestran insumos activos del depósito central.</p>
              </div>
              <span className="internal-requisition-count">{catalogo.length} insumos</span>
            </div>

            <div className="internal-requisition-add-row">
              <label className="internal-requisition-field">
                <span>Buscar insumo</span>
                <input
                  type="search"
                  value={busqueda}
                  onChange={(event) => {
                    setBusqueda(event.target.value);
                    setInsumoSeleccionado('');
                  }}
                  placeholder="Nombre o categoría"
                  disabled={cargando}
                />
              </label>
              <label className="internal-requisition-field">
                <span>Insumo autorizado</span>
                <select
                  value={insumoSeleccionado}
                  onChange={(event) => setInsumoSeleccionado(event.target.value)}
                  disabled={cargando || resultados.length === 0}
                >
                  <option value="">Seleccionar insumo</option>
                  {resultados.map((insumo) => (
                    <option key={insumo.insumoId} value={insumo.insumoId}>
                      {insumo.nombre} · {insumo.cantidadActual ?? 0} en stock
                    </option>
                  ))}
                </select>
              </label>
              <Button type="button" disabled={!insumoSeleccionado} onClick={agregarInsumo}>Agregar</Button>
            </div>

            {cargando && <p className="internal-requisition-muted">Cargando catálogo…</p>}
            {!cargando && catalogo.length === 0 && (
              <p className="internal-requisition-muted">No hay insumos activos autorizados en el depósito central.</p>
            )}
          </section>

          <section className="internal-requisition-details" aria-labelledby="internal-items-title">
            <div className="internal-requisition-section-heading">
              <div>
                <h2 id="internal-items-title">Insumos solicitados</h2>
                <p>Ajustá las cantidades antes de registrar la solicitud.</p>
              </div>
              <label className="internal-requisition-field internal-requisition-priority">
                <span>Prioridad</span>
                <select value={prioridad} onChange={(event) => setPrioridad(event.target.value)}>
                  {PRIORIDADES.map((option) => (
                    <option key={option.value} value={option.value}>{option.label}</option>
                  ))}
                </select>
              </label>
            </div>

            {items.length === 0 ? (
              <div className="internal-requisition-empty">Todavía no agregaste insumos.</div>
            ) : (
              <div className="internal-requisition-table-wrap">
                <table className="internal-requisition-table tabla-apilable">
                  <thead>
                    <tr><th>Insumo</th><th>Unidad</th><th>Stock actual</th><th>Cantidad</th><th>Acción</th></tr>
                  </thead>
                  <tbody>
                    {items.map((item) => (
                      <tr key={item.insumoId}>
                        <td><strong>{item.nombre}</strong><small>{item.categoria}</small></td>
                        <td>{item.unidadMedida || '—'}</td>
                        <td>{item.cantidadActual ?? 0}</td>
                        <td>
                          <input
                            type="number"
                            min="1"
                            step="1"
                            value={item.cantidadSolicitada}
                            aria-label={`Cantidad solicitada de ${item.nombre}`}
                            onChange={(event) => actualizarCantidad(item.insumoId, event.target.value)}
                          />
                        </td>
                        <td>
                          <button type="button" className="internal-requisition-remove" onClick={() => quitarInsumo(item.insumoId)}>
                            Quitar
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <label className="internal-requisition-field internal-requisition-notes">
            <span>Observaciones (opcional)</span>
            <textarea
              value={observaciones}
              onChange={(event) => setObservaciones(event.target.value)}
              maxLength={2000}
              rows={3}
              placeholder="Agregá contexto para el depósito central"
            />
          </label>

          <footer className="internal-requisition-footer">
            <span>La fecha y el usuario solicitante se asignan automáticamente.</span>
            <Button type="submit" disabled={guardando || cargando || items.length === 0}>
              {guardando ? 'Registrando…' : 'Registrar solicitud'}
            </Button>
          </footer>
        </form>
        )}

        <section className="internal-requisition-history" aria-labelledby="internal-history-title">
          <div className="internal-requisition-section-heading">
            <div>
              <h2 id="internal-history-title">Historial de solicitudes internas</h2>
              <p>{esAdmin
                ? `${historialVisible.length} de ${historial.length} solicitudes (activas y archivadas).`
                : 'Las solicitudes pendientes pueden editarse durante los primeros 10 minutos.'}</p>
            </div>
            {!esAdmin && (
              <Button type="button" onClick={abrirArchivadas}>
                Ver Archivados
              </Button>
            )}
          </div>

          {esAdmin && (
            <div className="internal-requisition-filters" role="search" aria-label="Filtros del historial">
              <label>Desde
                <input type="date" value={filtros.desde} max={filtros.hasta || undefined}
                  onChange={(e) => setFiltros({ ...filtros, desde: e.target.value })} />
              </label>
              <label>Hasta
                <input type="date" value={filtros.hasta} min={filtros.desde || undefined}
                  onChange={(e) => setFiltros({ ...filtros, hasta: e.target.value })} />
              </label>
              <label>Solicitante
                <input type="search" placeholder="Nombre" value={filtros.solicitante}
                  onChange={(e) => setFiltros({ ...filtros, solicitante: e.target.value })} />
              </label>
              <label>Estado
                <select value={filtros.estado} onChange={(e) => setFiltros({ ...filtros, estado: e.target.value })}>
                  <option value="">Todos</option>
                  {ESTADOS_FILTRO.map((estado) => <option key={estado} value={estado}>{etiquetaEstado(estado)}</option>)}
                </select>
              </label>
              <label>Prioridad
                <select value={filtros.prioridad} onChange={(e) => setFiltros({ ...filtros, prioridad: e.target.value })}>
                  <option value="">Todas</option>
                  {PRIORIDADES.map((p) => <option key={p.value} value={p.value}>{p.label}</option>)}
                </select>
              </label>
              <Button type="button" variant="secondary" size="sm" onClick={() => setFiltros(FILTROS_VACIOS)}
                disabled={Object.values(filtros).every((valor) => !valor)}>
                Limpiar filtros
              </Button>
            </div>
          )}

          {cargandoHistorial ? (
            <p className="internal-requisition-muted">Cargando historial…</p>
          ) : historialVisible.length === 0 ? (
            <div className="internal-requisition-empty">{historial.length === 0
              ? 'Todavía no hay solicitudes internas registradas.'
              : 'Ninguna solicitud coincide con los filtros.'}</div>
          ) : (
            <div className="internal-requisition-table-wrap internal-requisition-history-wrap">
              <table className="internal-requisition-table internal-requisition-history-table tabla-apilable">
                <colgroup>
                  <col className="history-col-date" />
                  <col className="history-col-status" />
                  <col className="history-col-priority" />
                  <col className="history-col-requester" />
                  <col className="history-col-actions" />
                </colgroup>
                <thead>
                  <tr>
                    <th>Fecha</th>
                    <th>Estado</th>
                    <th>Prioridad</th>
                    <th>Solicitante</th>
                    <th>Acciones</th>
                  </tr>
                </thead>
                <tbody>
                  {historialVisible.map((request) => (
                    <tr key={request.id}>
                      <td className="history-cell-date">{getRequestTimestamp(request) !== null
                        ? new Intl.DateTimeFormat('es-AR', {
                          dateStyle: 'short',
                          timeStyle: 'short',
                          hourCycle: 'h23',
                        }).format(new Date(getRequestTimestamp(request)))
                        : '—'}</td>
                      <td>
                        <span className="internal-requisition-badges">
                          <span className={`internal-requisition-badge ${
                            ESTADO_BADGE_CLASSES[request.estado] || 'is-neutral'
                          }`}>
                            {etiquetaEnum(request.estado)}
                          </span>
                          {esAdmin && request.archivado && (
                            <span className="internal-requisition-badge is-neutral">Archivado</span>
                          )}
                        </span>
                      </td>
                      <td>
                        <span className={`internal-requisition-badge ${
                          PRIORIDAD_BADGE_CLASSES[request.prioridad] || 'is-neutral'
                        }`}>
                          {etiquetaEnum(request.prioridad)}
                        </span>
                      </td>
                      <td className="history-cell-requester">
                        {request.solicitanteNombre || request.enfermeroNombre || '—'}
                      </td>
                      <td className="history-cell-actions">
                        <div className="internal-requisition-actions">
                          <Button
                            size="sm"
                            variant={!esAdmin && ESTADOS_REABASTECIBLES.includes(request.estado) ? 'secondary' : 'primary'}
                            className="internal-requisition-action"
                            type="button"
                            onClick={() => setModalSolicitud({ id: request.id, modo: 'detalle' })}
                          >
                            Detalle
                          </Button>
                          {!esAdmin && ESTADOS_REABASTECIBLES.includes(request.estado) && (
                            <Button
                              size="sm"
                              className="internal-requisition-action"
                              type="button"
                              onClick={() => setModalSolicitud({ id: request.id, modo: 'reabastecer' })}
                            >
                              Reabastecer
                            </Button>
                          )}
                          <Button
                            size="sm"
                            variant="ghost"
                            className="internal-requisition-action"
                            type="button"
                            disabled={descargando}
                            onClick={() => descargarPdf(request)}
                          >
                            {descargandoId === request.id ? 'Preparando…' : 'PDF'}
                          </Button>
                          {!esAdmin && estaEnVentanaDeEdicion(request) && (
                            <Button
                              size="sm"
                              variant="ghost"
                              className="internal-requisition-action"
                              type="button"
                              onClick={() => abrirEdicion(request)}
                            >
                              Editar
                            </Button>
                          )}
                          {!esAdmin && (
                          <Button
                            size="sm"
                            variant="ghost"
                            className="internal-requisition-action"
                            type="button"
                            disabled={actualizandoArchivoId === request.id}
                            onClick={() => alternarArchivo(request)}
                          >
                            {actualizandoArchivoId === request.id ? 'Archivando…' : 'Archivar'}
                          </Button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        {modalSolicitud && (
          <SolicitudInternaModal
            key={`${modalSolicitud.id}-${modalSolicitud.modo}`}
            solicitudId={modalSolicitud.id}
            modo={modalSolicitud.modo}
            onClose={() => setModalSolicitud(null)}
            onReabastecida={async (data) => {
              setModalSolicitud(null);
              setMensajeExito(`Solicitud #${data.id}: ingreso registrado en el depósito central (estado: ${etiquetaEstado(data.estado).toLowerCase()}).`);
              setHistorial((anteriores) => anteriores.map((request) => (request.id === data.id ? data : request)));
              await cargarHistorial();
            }}
          />
        )}

        {solicitudEditando && (
          <Modal open sinMarco onClose={() => setSolicitudEditando(null)} panelClassName="internal-requisition-modal" etiquetadoPor="internal-edit-title">
              <header className="internal-requisition-modal-header">
                <div>
                  <h2 id="internal-edit-title">Editar solicitud #{solicitudEditando.id}</h2>
                  <p>El plazo de edición vence a los 10 minutos desde su registro.</p>
                </div>
                <button
                  type="button"
                  className="internal-requisition-modal-close"
                  onClick={() => setSolicitudEditando(null)}
                  aria-label="Cerrar"
                >
                  ×
                </button>
              </header>

              <form onSubmit={guardarEdicion}>
                {errorEdicion && (
                  <div className="internal-requisition-alert is-error" role="alert">
                    {errorEdicion}
                  </div>
                )}
                <label className="internal-requisition-field internal-requisition-priority">
                  <span>Prioridad</span>
                  <select
                    value={prioridadEdicion}
                    onChange={(event) => setPrioridadEdicion(event.target.value)}
                  >
                    {PRIORIDADES.map((option) => (
                      <option key={option.value} value={option.value}>{option.label}</option>
                    ))}
                  </select>
                </label>

                <div className="internal-requisition-table-wrap internal-requisition-edit-items">
                  <table className="internal-requisition-table tabla-apilable">
                    <thead><tr><th>Insumo</th><th>Cantidad</th></tr></thead>
                    <tbody>
                      {itemsEdicion.map((item) => (
                        <tr key={item.insumoId}>
                          <td>{item.insumoNombre || `Insumo #${item.insumoId}`}</td>
                          <td>
                            <input
                              type="number"
                              min="1"
                              step="1"
                              value={item.cantidadSolicitada}
                              aria-label={`Cantidad solicitada de ${item.insumoNombre || item.insumoId}`}
                              onChange={(event) => actualizarCantidadEdicion(
                                item.insumoId, event.target.value,
                              )}
                            />
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                <footer className="internal-requisition-modal-actions">
                  <Button
                    type="button"
                    disabled={guardandoEdicion}
                    onClick={() => setSolicitudEditando(null)}
                  >
                    Cancelar
                  </Button>
                  <Button type="submit" disabled={guardandoEdicion}>
                    {guardandoEdicion ? 'Guardando…' : 'Guardar cambios'}
                  </Button>
                </footer>
              </form>
            </Modal>
        )}

        {mostrarArchivadas && (
          <Modal open sinMarco onClose={() => setMostrarArchivadas(false)} cerrarAlClickFuera panelClassName="internal-requisition-modal internal-requisition-archived-modal" etiquetadoPor="internal-archived-title">
              <header className="internal-requisition-modal-header">
                <div>
                  <h2 id="internal-archived-title">Solicitudes archivadas</h2>
                  <p>Desarchivá una solicitud para devolverla al historial principal.</p>
                </div>
                <button
                  type="button"
                  className="internal-requisition-modal-close"
                  onClick={() => setMostrarArchivadas(false)}
                  aria-label="Cerrar solicitudes archivadas"
                >
                  ×
                </button>
              </header>

              {mensajeExito && <div className="internal-requisition-alert is-success" role="status">{mensajeExito}</div>}
              {errorArchivadas && (
                <div className="internal-requisition-alert is-error" role="alert">
                  {errorArchivadas}
                </div>
              )}
              {cargandoArchivadas ? (
                <p className="internal-requisition-muted">Cargando solicitudes archivadas…</p>
              ) : solicitudesArchivadas.length === 0 ? (
                <div className="internal-requisition-empty">No hay solicitudes archivadas.</div>
              ) : (
                <div className="internal-requisition-table-wrap internal-requisition-archived-table-wrap">
                  <table className="internal-requisition-table internal-requisition-archived-table tabla-apilable">
                    <thead>
                      <tr>
                        <th>Fecha</th>
                        <th>Solicitante</th>
                        <th>Insumos</th>
                        <th>Acción</th>
                      </tr>
                    </thead>
                    <tbody>
                      {solicitudesArchivadas.map((request) => (
                        <tr key={request.id}>
                          <td className="history-cell-date">
                            {getRequestTimestamp(request) !== null
                              ? new Intl.DateTimeFormat('es-AR', {
                                dateStyle: 'short',
                                timeStyle: 'short',
                                hourCycle: 'h23',
                              }).format(new Date(getRequestTimestamp(request)))
                              : '—'}
                          </td>
                          <td>{request.solicitanteNombre || request.enfermeroNombre || '—'}</td>
                          <td>
                            {Array.isArray(request.items) && request.items.length > 0
                              ? request.items.map((item) => (
                                <div key={item.id || item.insumoId}>
                                  {item.insumoNombre || `Insumo #${item.insumoId}`}
                                  {' — '}
                                  {item.cantidadSolicitada ?? '—'}
                                </div>
                              ))
                              : 'Sin insumos'}
                          </td>
                          <td>
                            <Button
                              size="sm"
                              variant="secondary"
                              type="button"
                              disabled={actualizandoArchivoId === request.id}
                              onClick={() => alternarArchivo(request, true)}
                            >
                              {actualizandoArchivoId === request.id ? 'Restaurando…' : 'Desarchivar'}
                            </Button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </Modal>
        )}
      </main>
    </div>
  );
}
