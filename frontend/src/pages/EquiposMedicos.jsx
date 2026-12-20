import { useCallback, useEffect, useMemo, useState } from 'react';
import Sidebar from '../components/Sidebar';
import { equipoMedicoService } from '../services/api';
import './EquiposMedicos.css';
import useMensajeTemporal from '../hooks/useMensajeTemporal';
import { comoLista } from '../utils/listas';
import { diaLocalServidor, enRangoDias, formatearFechaHora, formatearSoloFecha } from '../utils/fechas';
import { hoyIso, reglas } from '../utils/validaciones';
import Modal from '../components/ui/Modal';
import Tabs from '../components/ui/Tabs';
import useConfirm from '../hooks/useConfirm';
import { etiquetaEstado } from '../utils/estados';
import EncabezadoSeccion from '../components/ui/EncabezadoSeccion';
import Button from '../components/ui/Button';
import useEnVivo from '../hooks/useEnVivo';

const TABS = [
  { id: 'inventario', label: 'Inventario' },
  { id: 'historial', label: 'Historial' },
  { id: 'operativos', label: 'Equipos operativos' },
];

const SUPPORTED_EQUIPMENT_TYPES = new Set([
  'CARDIODESFIBRILADOR',
  'ELECTROCARDIOGRAFO',
  'RESPIRADOR',
]);

const MOVEMENT_ACTIONS = [
  { id: 'ASIGNACION', label: 'Asignación inicial' },
  { id: 'REEMPLAZO', label: 'Reemplazo' },
  { id: 'RETIRO', label: 'Retiro del móvil' },
  { id: 'ENVIO', label: 'Envío a mantenimiento correctivo' },
  { id: 'RECEPCION', label: 'Recepción de reparación' },
  { id: 'PREVENTIVO', label: 'Mantenimiento preventivo' },
];

const initialForm = {
  action: 'ASIGNACION',
  tipo: '',
  numeroSerie: '',
  marca: '',
  modelo: '',
  equipoId: '',
  equipoSalienteId: '',
  equipoEntranteId: '',
  movilId: '',
  responsableId: '',
  fechaRealizacion: hoyIso(),
  motivo: '',
  observaciones: '',
  // true cuando el modal se abre desde la fila de un equipo: operación y equipo quedan fijos
  bloqueado: false,
};

const FILTROS_INVENTARIO_VACIOS = { tipo: '', estado: '', ubicacion: '', mantenimiento: '' };
const FILTROS_HISTORIAL_VACIOS = { tipo: '', evento: '', movil: '', desde: '', hasta: '' };
const hayFiltrosActivos = (filtros) => Object.values(filtros).some(Boolean);

/** Día local del evento: con hora real si la hay; si no, la fecha de realización (registros viejos). */
const diaEvento = (item) => (item.fechaHora ? diaLocalServidor(item.fechaHora) : item.fechaRealizacion || '');

const getError = (error) => error.response?.data?.message || error.message || 'No se pudo completar la operación.';

/** EN_MANTENIMIENTO es el estado vigente; MANTENIMIENTO es el valor histórico equivalente. */
const ESTADOS_EN_MANTENIMIENTO = ['EN_MANTENIMIENTO', 'MANTENIMIENTO'];

/**
 * Estados unificados que ve el usuario (varios valores del sistema significan lo mismo):
 * Operativo = asignado a un móvil · Disponible = funcionando en el depósito · Mantenimiento ·
 * Averiado = en el depósito de backup pero no funciona (incluye "fuera de servicio") · Baja.
 */
const ESTADOS_UNIFICADOS = [
  { id: 'OPERATIVO', etiqueta: 'Operativo', clase: 'operativo' },
  { id: 'DISPONIBLE', etiqueta: 'Disponible', clase: 'disponible' },
  { id: 'MANTENIMIENTO', etiqueta: 'Mantenimiento', clase: 'mantenimiento' },
  { id: 'AVERIADO', etiqueta: 'Averiado', clase: 'averiado' },
  { id: 'BAJA', etiqueta: 'Baja', clase: 'baja' },
];

function estadoUnificado(item) {
  const estado = item?.estado;
  if (estado === 'BAJA') return 'BAJA';
  if (ESTADOS_EN_MANTENIMIENTO.includes(estado)) return 'MANTENIMIENTO';
  // El servidor guarda "averiado" como FUERA_DE_SERVICIO (no es una baja)
  if (estado === 'AVERIADO' || estado === 'FUERA_DE_SERVICIO') return 'AVERIADO';
  return item?.ubicacion === 'MOVIL' ? 'OPERATIVO' : 'DISPONIBLE';
}

function EstadoEquipoBadge({ item }) {
  const unificado = ESTADOS_UNIFICADOS.find((e) => e.id === estadoUnificado(item));
  return <span className={`medical-status medical-status--${unificado.clase}`}>{unificado.etiqueta}</span>;
}

function StatusBadge({ value }) {
  const slug = String(value || 'SIN_ESTADO').toLowerCase().replaceAll('_', '-');
  return <span className={`medical-status medical-status--${slug}`}>{etiquetaEstado(value)}</span>;
}

export default function EquiposMedicos() {
  const confirmar = useConfirm();
  const [tab, setTab] = useState('inventario');
  const [equipos, setEquipos] = useState([]);
  const [todosEquipos, setTodosEquipos] = useState([]);
  const [tipos, setTipos] = useState([]);
  const [insumosReutilizables, setInsumosReutilizables] = useState([]);
  const [moviles, setMoviles] = useState([]);
  const [responsables, setResponsables] = useState([]);
  const [operativos, setOperativos] = useState([]);
  const [historial, setHistorial] = useState([]);
  const [filtros, setFiltros] = useState(FILTROS_INVENTARIO_VACIOS);
  const [filtrosHistorial, setFiltrosHistorial] = useState(FILTROS_HISTORIAL_VACIOS);
  const [movilesExpandidos, setMovilesExpandidos] = useState(() => new Set());
  const [modal, setModal] = useState('');
  const [form, setForm] = useState(initialForm);
  const [equipoBaja, setEquipoBaja] = useState(null);
  const [baja, setBaja] = useState({ motivo: '', observaciones: '' });
  const [mapping, setMapping] = useState({ tipo: '', insumoId: '' });
  const [clasificacion, setClasificacion] = useState({ equipoId: null, tipo: '', observaciones: '' });
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useMensajeTemporal();

  const loadReferences = useCallback(async () => {
    const [typesResponse, mobilesResponse, responsibleResponse, insumosResponse] = await Promise.all([
      equipoMedicoService.tipos(),
      equipoMedicoService.moviles(),
      equipoMedicoService.responsables(),
      equipoMedicoService.insumosReutilizables(),
    ]);
    setTipos(comoLista(typesResponse.data).filter((item) => SUPPORTED_EQUIPMENT_TYPES.has(item.codigo)));
    setMoviles(comoLista(mobilesResponse.data));
    setResponsables(comoLista(responsibleResponse.data));
    setInsumosReutilizables(comoLista(insumosResponse.data));
  }, []);

  const loadInventory = useCallback(async () => {
    // El estado se filtra acá, con los estados unificados (el servidor no los conoce)
    const params = Object.fromEntries(Object.entries(filtros).filter(([clave, value]) => value && clave !== 'estado'));
    const [filteredResponse, allResponse] = await Promise.all([
      equipoMedicoService.inventario(params),
      equipoMedicoService.inventario(),
    ]);
    setEquipos(comoLista(filteredResponse.data).filter((item) => SUPPORTED_EQUIPMENT_TYPES.has(item.tipo)
      && (!filtros.estado || estadoUnificado(item) === filtros.estado)));
    setTodosEquipos(comoLista(allResponse.data).filter((item) => SUPPORTED_EQUIPMENT_TYPES.has(item.tipo)));
  }, [filtros]);
  // Tiempo real: recarga cuando otro rol cambia estos datos, sin refrescar la página.
  useEnVivo(['equipos-medicos', 'equipos', 'moviles'], () => { loadInventory(); });

  const loadSecondary = useCallback(async () => {
    const [historyResponse, operatingResponse] = await Promise.all([
      equipoMedicoService.historial(),
      equipoMedicoService.operativos(),
    ]);
    setHistorial(comoLista(historyResponse.data).filter((item) => SUPPORTED_EQUIPMENT_TYPES.has(item.tipoEquipo)));
    setOperativos(comoLista(operatingResponse.data).map((movil) => ({
      ...movil,
      equipos: comoLista(movil.equipos).filter((item) => SUPPORTED_EQUIPMENT_TYPES.has(item.tipo)),
    })));
  }, []);

  const refresh = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      await Promise.all([loadReferences(), loadInventory(), loadSecondary()]);
    } catch (exception) {
      setError(getError(exception));
    } finally {
      setLoading(false);
    }
  }, [loadInventory, loadReferences, loadSecondary]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  const opcionesHistorial = useMemo(() => ({
    tipos: [...new Set(historial.map((item) => item.tipoEquipo).filter(Boolean))].sort(),
    eventos: [...new Set(historial.map((item) => item.tipoEvento).filter(Boolean))].sort(),
    moviles: [...new Set(historial.flatMap((item) => [item.movilNuevo, item.movilAnterior]).filter(Boolean))].sort(),
  }), [historial]);

  const historialFiltrado = useMemo(() => historial.filter((item) => (
    (!filtrosHistorial.tipo || item.tipoEquipo === filtrosHistorial.tipo)
    && (!filtrosHistorial.evento || item.tipoEvento === filtrosHistorial.evento)
    && (!filtrosHistorial.movil || [item.movilNuevo, item.movilAnterior].includes(filtrosHistorial.movil))
    && enRangoDias(diaEvento(item), filtrosHistorial.desde, filtrosHistorial.hasta)
  )), [historial, filtrosHistorial]);

  const alternarMovil = (movilId) => setMovilesExpandidos((actuales) => {
    const siguientes = new Set(actuales);
    if (siguientes.has(movilId)) siguientes.delete(movilId); else siguientes.add(movilId);
    return siguientes;
  });

  const availableEquipment = useMemo(() => todosEquipos.filter((item) => (
    ['OPERATIVO', 'FUNCIONANDO', 'DISPONIBLE'].includes(item.estado)
    && item.ubicacion === 'DEPOSITO_ENFERMERIA'
  )), [todosEquipos]);

  const assignedEquipment = useMemo(
    () => todosEquipos.filter((item) => item.ubicacion === 'MOVIL' && item.estado !== 'BAJA'),
    [todosEquipos],
  );

  const submit = async (event) => {
    event.preventDefault();
    if (modal === 'alta') {
      const errorAlta = (reglas.numeroSerie(form.numeroSerie.trim()) && `Número de serie: ${reglas.numeroSerie(form.numeroSerie.trim())}`)
        || (reglas.conLetras(form.marca.trim()) && `Marca: ${reglas.conLetras(form.marca.trim())}`);
      if (errorAlta) {
        setError(errorAlta);
        return;
      }
    }
    setSaving(true);
    setError('');
    try {
      if (modal === 'alta') {
        await equipoMedicoService.registrar({
          tipo: form.tipo,
          numeroSerie: form.numeroSerie.trim(),
          marca: form.marca.trim() || null,
          modelo: form.modelo.trim() || null,
        });
        setNotice('Equipo registrado correctamente.');
      } else if (modal === 'baja') {
        if (!(await confirmar({ titulo: 'Dar de baja', mensaje: `¿Dar de baja el equipo ${equipoBaja.numeroSerie}? Esta acción no se puede deshacer.`, textoConfirmar: 'Dar de baja', tono: 'danger' }))) return;
        await equipoMedicoService.darDeBaja(equipoBaja.id, baja);
        setNotice('Equipo dado de baja lógicamente.');
      } else if (modal === 'mapping') {
        await equipoMedicoService.asociarInsumo(mapping.tipo, Number(mapping.insumoId));
        setNotice('Asociación guardada. Los nuevos controles usarán la asignación física vigente.');
      } else if (modal === 'clasificacion') {
        await equipoMedicoService.clasificarTipo(clasificacion.equipoId, {
          tipo: clasificacion.tipo,
          observaciones: clasificacion.observaciones.trim() || null,
        });
        setNotice('Tipo clasificado y registrado en el historial.');
      } else {
        if (!(await confirmar({ titulo: 'Registrar movimiento', mensaje: 'El movimiento queda en el historial y no se puede modificar.', textoConfirmar: 'Registrar' }))) return;
        const common = {
          responsableId: form.responsableId ? Number(form.responsableId) : null,
          motivo: form.motivo.trim(),
          observaciones: form.observaciones.trim() || null,
        };
        switch (form.action) {
          case 'ASIGNACION':
            await equipoMedicoService.asignar({
              ...common, equipoId: Number(form.equipoId), movilId: Number(form.movilId),
            });
            break;
          case 'REEMPLAZO':
            await equipoMedicoService.reemplazar({
              ...common,
              equipoSalienteId: Number(form.equipoSalienteId),
              equipoEntranteId: Number(form.equipoEntranteId),
              movilId: Number(form.movilId),
            });
            break;
          case 'RETIRO':
            await equipoMedicoService.retirar({ ...common, equipoId: Number(form.equipoId) });
            break;
          case 'ENVIO':
            await equipoMedicoService.enviarMantenimiento({ ...common, equipoId: Number(form.equipoId) });
            break;
          case 'PREVENTIVO':
            await equipoMedicoService.registrarPreventivo({
              equipoId: Number(form.equipoId),
              fechaRealizacion: form.fechaRealizacion,
              responsableId: Number(form.responsableId),
              observaciones: form.observaciones.trim() || null,
            });
            break;
          case 'RECEPCION':
            await equipoMedicoService.recibirCorrectivo({
              equipoId: Number(form.equipoId),
              fechaRealizacion: form.fechaRealizacion,
              // Opcional al recibir: si no se elige, queda registrado el coordinador que recibe.
              responsableId: form.responsableId ? Number(form.responsableId) : null,
              observaciones: form.observaciones.trim() || null,
            });
            break;
          default:
            throw new Error('Seleccione una operación válida.');
        }
        setNotice('Operación registrada correctamente.');
      }
      setModal('');
      setEquipoBaja(null);
      setForm(initialForm);
      await refresh();
    } catch (exception) {
      setError(getError(exception));
    } finally {
      setSaving(false);
    }
  };

  const abrirVinculo = () => {
    const tipo = tipos[0];
    setMapping({ tipo: tipo?.codigo || '', insumoId: tipo?.insumoId ? String(tipo.insumoId) : '' });
    setModal('mapping');
    setError('');
  };

  // Un solo botón "Mantenimiento" por fila: primero se elige preventivo o correctivo.
  const [equipoMantenimiento, setEquipoMantenimiento] = useState(null);
  const elegirMantenimiento = (item) => {
    setEquipoMantenimiento(item);
    setError('');
    setModal('elegir-mantenimiento');
  };

  const openAction = (action, equipoId = '') => {
    setForm({
      ...initialForm,
      action,
      equipoId: equipoId ? String(equipoId) : '',
      fechaRealizacion: hoyIso(),
      // Abierto desde la fila de un equipo: operación y equipo quedan fijos.
      bloqueado: ['RECEPCION', 'PREVENTIVO', 'ENVIO'].includes(action) && Boolean(equipoId),
    });
    setError('');
    setModal('movimiento');
  };

  const activeOutgoing = form.movilId
    ? assignedEquipment.filter((item) => String(item.movilId) === form.movilId)
    : assignedEquipment;

  const selectedOutgoing = todosEquipos.find((item) => String(item.id) === form.equipoSalienteId);
  const incomingOptions = availableEquipment.filter((item) => (
    !selectedOutgoing || item.tipo === selectedOutgoing.tipo
  ));
  const needsEquipment = ['RETIRO', 'ENVIO', 'PREVENTIVO', 'RECEPCION'].includes(form.action);
  const equipmentOptions = form.action === 'RECEPCION'
    ? todosEquipos.filter((item) => ESTADOS_EN_MANTENIMIENTO.includes(item.estado))
    : form.action === 'PREVENTIVO'
    ? todosEquipos.filter((item) => item.estado !== 'BAJA')
    : form.action === 'ENVIO'
      ? todosEquipos.filter((item) => item.estado !== 'BAJA' && !ESTADOS_EN_MANTENIMIENTO.includes(item.estado))
      : assignedEquipment;

  return (
    <div className="medical-layout">
      <Sidebar />
      <main className="medical-page">
        <EncabezadoSeccion
          antetitulo="Gestión de activos clínicos"
          titulo="Equipos médicos"
          descripcion="Inventario, asignaciones y mantenimiento de ECG, cardiodesfibriladores y respiradores."
          acciones={<>
            <Button variant="secondary" onClick={abrirVinculo}>Vincular elemento de control</Button>
            <Button variant="secondary" onClick={() => openAction('ASIGNACION')}>Registrar movimiento</Button>
            <Button onClick={() => { setError(''); setForm(initialForm); setModal('alta'); }}>Alta de equipo</Button>
          </>}
        />

        {error && <div className="medical-alert" role="alert">{error}</div>}
        {notice && <div className="medical-notice" role="status">{notice}<button type="button" onClick={() => setNotice('')}>×</button></div>}

        <Tabs
          ariaLabel="Secciones de equipos médicos"
          items={TABS.map((item) => ({ ...item, badge: item.id === 'inventario' ? equipos.length : undefined }))}
          value={tab}
          onChange={setTab}
        />

        {tab === 'inventario' && (
          <section className="medical-panel">
            <div className="medical-panel-heading">
              <div><h2>Inventario</h2><p>{equipos.length} equipos registrados</p></div>
            </div>
            <div className="medical-filters">
              <label>Tipo
                <select value={filtros.tipo} onChange={(event) => setFiltros({ ...filtros, tipo: event.target.value })}>
                  <option value="">Todos</option>
                  {tipos.map((item) => <option key={item.codigo} value={item.codigo}>{item.nombre}</option>)}
                </select>
              </label>
              <label>Estado
                <select value={filtros.estado} onChange={(event) => setFiltros({ ...filtros, estado: event.target.value })}>
                  <option value="">Todos</option>
                  {ESTADOS_UNIFICADOS.map((estado) => (
                    <option key={estado.id} value={estado.id}>{estado.etiqueta}</option>
                  ))}
                </select>
              </label>
              <label>Ubicación
                <select value={filtros.ubicacion} onChange={(event) => setFiltros({ ...filtros, ubicacion: event.target.value })}>
                  <option value="">Todas</option>
                  {['MOVIL', 'DEPOSITO_ENFERMERIA', 'CENTRO_REPARACION', 'RETIRADO_BAJA'].map((value) => (
                    <option key={value} value={value}>{etiquetaEstado(value)}</option>
                  ))}
                </select>
              </label>
              <label>Mantenimiento preventivo
                <select value={filtros.mantenimiento} onChange={(event) => setFiltros({ ...filtros, mantenimiento: event.target.value })}>
                  <option value="">Todos</option>
                  {['SIN_REGISTRO', 'VIGENTE', 'PROXIMO_A_VENCER', 'VENCIDO'].map((value) => (
                    <option key={value} value={value}>{etiquetaEstado(value)}</option>
                  ))}
                </select>
              </label>
              <div className="medical-filters-acciones">
                <Button type="button" variant="secondary" size="sm" onClick={() => setFiltros(FILTROS_INVENTARIO_VACIOS)}
                  disabled={!hayFiltrosActivos(filtros)}>
                  Limpiar filtros
                </Button>
              </div>
            </div>
            <div className="medical-table-wrap">
              <table className="medical-table tabla-apilable">
                <thead><tr>
                  <th>Tipo / equipo</th><th>Número de serie</th><th>Estado</th><th>Ubicación</th><th>Preventivo</th><th>Próximo vencimiento</th><th>Acciones</th>
                </tr></thead>
                <tbody>
                  {equipos.map((item) => (
                    <tr key={item.id}>
                      <td><strong>{item.tipoNombre || item.tipo || 'Sin tipo'}</strong><small>{[item.marca, item.modelo].filter(Boolean).join(' · ') || '—'}</small></td>
                      <td className="medical-serial">{item.numeroSerie}</td>
                      <td><EstadoEquipoBadge item={item} /></td>
                      <td>{item.ubicacion ? etiquetaEstado(item.ubicacion) : ''}{item.movilNombre && <small>{item.movilNombre}</small>}</td>
                      <td><StatusBadge value={item.mantenimientoPreventivo} /></td>
                      <td>{item.proximoVencimiento || '—'}</td>
                      <td>
                        <div className="medical-row-actions">
                          {!item.tipo && <button type="button" className="medical-action" title="Asignar el tipo de equipo" onClick={() => {
                            setClasificacion({ equipoId: item.id, tipo: tipos[0]?.codigo || '', observaciones: '' });
                            setModal('clasificacion');
                            setError('');
                          }}>Clasificar</button>}
                          {ESTADOS_EN_MANTENIMIENTO.includes(item.estado) && (
                            <button
                              type="button"
                              className="medical-action medical-action--primary"
                              title="Registrar que el equipo volvió de reparación y está funcionando"
                              onClick={() => openAction('RECEPCION', item.id)}
                            ><span aria-hidden="true">↩</span> Recibir</button>
                          )}
                          {item.estado !== 'BAJA' && !ESTADOS_EN_MANTENIMIENTO.includes(item.estado) && (
                            <button
                              type="button"
                              className="medical-action"
                              title="Registrar mantenimiento preventivo o enviar a reparación"
                              onClick={() => elegirMantenimiento(item)}
                            ><span aria-hidden="true">🔧</span> Mantenimiento</button>
                          )}
                          {item.estado !== 'BAJA' && (
                            <button
                              type="button"
                              className="medical-action medical-action--danger"
                              title="Dar de baja el equipo"
                              onClick={() => { setEquipoBaja(item); setBaja({ motivo: '', observaciones: '' }); setModal('baja'); setError(''); }}
                            ><span aria-hidden="true">⛔</span> Baja</button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                  {!loading && equipos.length === 0 && <tr><td colSpan="7" className="medical-empty">No hay equipos que coincidan con los filtros.</td></tr>}
                </tbody>
              </table>
            </div>
          </section>
        )}

        {tab === 'historial' && (
          <section className="medical-panel">
            <div className="medical-panel-heading"><div><h2>Historial inmutable</h2><p>Movimientos y mantenimientos ordenados cronológicamente · {historialFiltrado.length} de {historial.length} eventos</p></div></div>
            <div className="medical-filters medical-filters--historial">
              <label>Tipo de equipo
                <select value={filtrosHistorial.tipo} onChange={(event) => setFiltrosHistorial({ ...filtrosHistorial, tipo: event.target.value })}>
                  <option value="">Todos</option>
                  {opcionesHistorial.tipos.map((value) => (
                    <option key={value} value={value}>{tipos.find((item) => item.codigo === value)?.nombre || etiquetaEstado(value)}</option>
                  ))}
                </select>
              </label>
              <label>Evento
                <select value={filtrosHistorial.evento} onChange={(event) => setFiltrosHistorial({ ...filtrosHistorial, evento: event.target.value })}>
                  <option value="">Todos</option>
                  {opcionesHistorial.eventos.map((value) => <option key={value} value={value}>{etiquetaEstado(value)}</option>)}
                </select>
              </label>
              <label>Móvil
                <select value={filtrosHistorial.movil} onChange={(event) => setFiltrosHistorial({ ...filtrosHistorial, movil: event.target.value })}>
                  <option value="">Todos</option>
                  {opcionesHistorial.moviles.map((value) => <option key={value} value={value}>{value}</option>)}
                </select>
              </label>
              <label>Desde
                <input type="date" value={filtrosHistorial.desde} max={filtrosHistorial.hasta || undefined}
                  onChange={(event) => setFiltrosHistorial({ ...filtrosHistorial, desde: event.target.value })} />
              </label>
              <label>Hasta
                <input type="date" value={filtrosHistorial.hasta} min={filtrosHistorial.desde || undefined}
                  onChange={(event) => setFiltrosHistorial({ ...filtrosHistorial, hasta: event.target.value })} />
              </label>
              <div className="medical-filters-acciones">
                <Button type="button" variant="secondary" size="sm" onClick={() => setFiltrosHistorial(FILTROS_HISTORIAL_VACIOS)}
                  disabled={!hayFiltrosActivos(filtrosHistorial)}>
                  Limpiar filtros
                </Button>
              </div>
            </div>
            <div className="medical-table-wrap">
              <table className="medical-table tabla-apilable">
                <thead><tr><th>Fecha</th><th>Evento</th><th>Equipo</th><th>Móvil</th><th>Actor / responsable</th><th>Motivo</th><th>Estado / ubicación</th></tr></thead>
                <tbody>
                  {historialFiltrado.map((item) => (
                    <tr key={`${item.tipoEvento}-${item.id}`}>
                      <td>
                        {item.fechaHora ? formatearFechaHora(item.fechaHora) : formatearSoloFecha(item.fechaRealizacion)}
                        {item.fechaRealizacion && item.fechaHora && diaEvento({ fechaHora: item.fechaHora }) !== item.fechaRealizacion && (
                          <small>Realizado: {formatearSoloFecha(item.fechaRealizacion)}</small>
                        )}
                      </td>
                      <td><StatusBadge value={item.tipoEvento} /></td>
                      <td>
                        <strong>{item.tipoEquipo || 'Equipo'}</strong>
                        <small>{item.numeroSerie || 'Serie no registrada'}</small>
                        {(item.marca || item.modelo) && <small>{[item.marca, item.modelo].filter(Boolean).join(' · ')}</small>}
                      </td>
                      <td>{item.movilNuevo || item.movilAnterior || '—'}</td>
                      <td>{item.actor || '—'}{item.responsable && <small>Responsable: {item.responsable}</small>}</td>
                      <td>{item.motivo || '—'}{item.observaciones && <small>{item.observaciones}</small>}</td>
                      <td>
                        <small>{[item.estadoAnterior, item.estadoNuevo].filter(Boolean).join(' → ') || '—'}</small>
                        <small>{[item.ubicacionAnterior, item.ubicacionNueva].filter(Boolean).join(' → ') || '—'}</small>
                      </td>
                    </tr>
                  ))}
                  {!loading && historial.length === 0 && <tr><td colSpan="7" className="medical-empty">Todavía no hay eventos registrados.</td></tr>}
                  {!loading && historial.length > 0 && historialFiltrado.length === 0 && (
                    <tr><td colSpan="7" className="medical-empty">No hay eventos que coincidan con los filtros.</td></tr>
                  )}
                </tbody>
              </table>
            </div>
          </section>
        )}

        {tab === 'operativos' && (
          <section className="medical-operating-grid">
            {operativos.map((movil) => {
              const expandido = movilesExpandidos.has(movil.movilId);
              const idDetalle = `medical-mobile-detalle-${movil.movilId}`;
              return (
                <article className={`medical-mobile-card ${expandido ? 'is-open' : ''}`} key={movil.movilId}>
                  <header className="medical-mobile-card__header">
                    <h2>{String(movil.movil || '').replace(' · ', ' - ')}</h2>
                    <button type="button" className="medical-action" aria-expanded={expandido} aria-controls={idDetalle}
                      onClick={() => alternarMovil(movil.movilId)}>
                      {expandido ? 'Ocultar detalle' : 'Ver detalle'} <span aria-hidden="true">{expandido ? '▲' : '▼'}</span>
                    </button>
                  </header>
                  {expandido && (
                    <div className="medical-mobile-equipment" id={idDetalle}>
                      {movil.equipos.map((item) => (
                        <div className={`medical-mobile-equipment-row ${item.faltante ? 'is-missing' : ''}`} key={item.tipo}>
                          <div><strong>{item.tipoNombre}</strong><small>{item.numeroSerie || 'Sin asignación vigente'}</small></div>
                          {item.faltante ? <StatusBadge value="FALTANTE" /> : <EstadoEquipoBadge item={{ ...item, ubicacion: 'MOVIL' }} />}
                        </div>
                      ))}
                      {movil.equipos.length === 0 && <p className="medical-empty">Sin equipos asignados.</p>}
                    </div>
                  )}
                </article>
              );
            })}
            {!loading && operativos.length === 0 && <div className="medical-panel medical-empty">No hay móviles operativos.</div>}
          </section>
        )}

        {loading && <div className="medical-loading">Cargando datos del módulo…</div>}
      </main>

      {modal === 'elegir-mantenimiento' && equipoMantenimiento && (
        <Modal open sinMarco onClose={() => setModal('')} cerrarAlClickFuera panelClassName="medical-modal medical-modal--chico" etiquetadoPor="medical-elegir-title">
            <header><div><p className="medical-eyebrow">Mantenimiento</p><h2 id="medical-elegir-title">
              {equipoMantenimiento.tipoNombre || 'Equipo'} · N° {equipoMantenimiento.numeroSerie}
            </h2></div><button type="button" className="medical-close" onClick={() => setModal('')} aria-label="Cerrar">×</button></header>
            <div className="medical-elegir">
              <button type="button" onClick={() => openAction('PREVENTIVO', equipoMantenimiento.id)}>
                <span aria-hidden="true">🗓</span>
                <strong>Preventivo</strong>
                <small>Control programado. El equipo sigue en uso.</small>
              </button>
              <button type="button" onClick={() => openAction('ENVIO', equipoMantenimiento.id)}>
                <span aria-hidden="true">🛠</span>
                <strong>Correctivo</strong>
                <small>Falla o avería. Se envía a reparación.</small>
              </button>
            </div>
          </Modal>
      )}

      {modal && modal !== 'elegir-mantenimiento' && (
        <Modal open sinMarco onClose={() => setModal('')} panelClassName="medical-modal" etiquetadoPor="medical-modal-title">
            <header><div><p className="medical-eyebrow">Gestión de activos</p><h2 id="medical-modal-title">
              {modal === 'alta' ? 'Alta de equipo' : modal === 'baja' ? 'Baja lógica de equipo' : modal === 'mapping' ? 'Vincular al control de móvil' : modal === 'clasificacion' ? 'Clasificar equipo existente' : 'Registrar operación'}
            </h2></div><button type="button" className="medical-close" onClick={() => setModal('')} aria-label="Cerrar">×</button></header>
            {error && <div className="medical-alert" role="alert">{error}</div>}
            <form onSubmit={submit}>
              {modal === 'alta' && (
                <div className="medical-form-grid">
                  <label>Tipo de equipo
                    <select required value={form.tipo} onChange={(event) => setForm({ ...form, tipo: event.target.value })}>
                      <option value="">Seleccionar</option>{tipos.map((item) => <option key={item.codigo} value={item.codigo}>{item.nombre}</option>)}
                    </select>
                  </label>
                  <label>Número de serie<input required maxLength="100" placeholder="Ej.: CDF-2024-0012 (CDF, ECG o RSP · año · número)" value={form.numeroSerie} onChange={(event) => setForm({ ...form, numeroSerie: event.target.value })} /></label>
                  <label>Marca (opcional)<input maxLength="255" value={form.marca} onChange={(event) => setForm({ ...form, marca: event.target.value })} /></label>
                  <label>Modelo (opcional)<input maxLength="255" value={form.modelo} onChange={(event) => setForm({ ...form, modelo: event.target.value })} /></label>
                </div>
              )}
              {modal === 'baja' && (
                <div className="medical-form-grid">
                  <p className="medical-form-note">Equipo: <strong>{equipoBaja?.tipoNombre} · {equipoBaja?.numeroSerie}</strong>. Se conserva su historial y no podrá volver a asignarse.</p>
                  <label>Motivo<input required maxLength="500" value={baja.motivo} onChange={(event) => setBaja({ ...baja, motivo: event.target.value })} /></label>
                  <label className="medical-span-two">Observaciones<textarea maxLength="4000" rows="3" value={baja.observaciones} onChange={(event) => setBaja({ ...baja, observaciones: event.target.value })} /></label>
                </div>
              )}
              {modal === 'mapping' && (
                <div className="medical-form-grid">
                  <p className="medical-form-note">
                    No se infieren correspondencias por nombre. Vincule el tipo únicamente después de verificar qué elemento de la plantilla representa ese equipo físico.
                  </p>
                  <label>Tipo físico
                    <select required value={mapping.tipo} onChange={(event) => {
                      const tipo = tipos.find((item) => item.codigo === event.target.value);
                      setMapping({ tipo: event.target.value, insumoId: tipo?.insumoId ? String(tipo.insumoId) : '' });
                    }}>
                      {tipos.map((item) => <option key={item.codigo} value={item.codigo}>{item.nombre}</option>)}
                    </select>
                  </label>
                  <label>Elemento en la plantilla
                    <select required value={mapping.insumoId} onChange={(event) => setMapping({ ...mapping, insumoId: event.target.value })}>
                      <option value="">Seleccionar insumo reutilizable</option>
                      {insumosReutilizables.map((item) => <option key={item.id} value={item.id}>{item.nombre}</option>)}
                    </select>
                  </label>
                </div>
              )}
              {modal === 'clasificacion' && (
                <div className="medical-form-grid">
                  <p className="medical-form-note">
                    Asigne el tipo físico solo si está verificado en el equipo y su documentación. Se conservarán su ID, serie y asignaciones; la clasificación quedará auditada.
                  </p>
                  <label className="medical-span-two">Tipo de equipo
                    <select required value={clasificacion.tipo} onChange={(event) => setClasificacion({ ...clasificacion, tipo: event.target.value })}>
                      {tipos.map((item) => <option key={item.codigo} value={item.codigo}>{item.nombre}</option>)}
                    </select>
                  </label>
                  <label className="medical-span-two">Observaciones<textarea maxLength="4000" rows="3" value={clasificacion.observaciones} onChange={(event) => setClasificacion({ ...clasificacion, observaciones: event.target.value })} /></label>
                </div>
              )}
              {modal === 'movimiento' && (
                <div className="medical-form-grid">
                  <label className="medical-span-two">Operación
                    <select value={form.action} disabled={form.bloqueado} onChange={(event) => setForm({ ...initialForm, action: event.target.value })}>
                      {MOVEMENT_ACTIONS.map((item) => <option key={item.id} value={item.id}>{item.label}</option>)}
                    </select>
                  </label>
                  {['ASIGNACION', 'REEMPLAZO'].includes(form.action) && (
                    <label>Móvil
                      <select required value={form.movilId} onChange={(event) => setForm({ ...form, movilId: event.target.value, equipoSalienteId: '', equipoEntranteId: '' })}>
                        <option value="">Seleccionar móvil operativo</option>{moviles.map((item) => <option key={item.id} value={item.id}>{item.etiqueta}</option>)}
                      </select>
                    </label>
                  )}
                  {form.action === 'ASIGNACION' && (
                    <label>Equipo entrante
                      <select required value={form.equipoId} onChange={(event) => setForm({ ...form, equipoId: event.target.value })}>
                        <option value="">Seleccionar equipo disponible</option>{availableEquipment.map((item) => <option key={item.id} value={item.id}>{item.tipoNombre} · {item.numeroSerie}</option>)}
                      </select>
                    </label>
                  )}
                  {form.action === 'REEMPLAZO' && (
                    <>
                      <label>Equipo saliente
                        <select required value={form.equipoSalienteId} onChange={(event) => setForm({ ...form, equipoSalienteId: event.target.value, equipoEntranteId: '' })}>
                          <option value="">Seleccionar asignado al móvil</option>{activeOutgoing.map((item) => <option key={item.id} value={item.id}>{item.tipoNombre} · {item.numeroSerie}</option>)}
                        </select>
                      </label>
                      <label>Equipo entrante
                        <select required value={form.equipoEntranteId} onChange={(event) => setForm({ ...form, equipoEntranteId: event.target.value })}>
                          <option value="">Seleccionar equipo disponible</option>{incomingOptions.map((item) => <option key={item.id} value={item.id}>{item.tipoNombre} · {item.numeroSerie}</option>)}
                        </select>
                      </label>
                      <label>Motivo
                        <select required value={form.motivo} onChange={(event) => setForm({ ...form, motivo: event.target.value })}>
                          <option value="">Seleccionar motivo</option><option value="EQUIPO_AVERIADO">Equipo averiado</option><option value="CAMBIO_EQUIPO">Cambio programado</option>
                        </select>
                      </label>
                    </>
                  )}
                  {needsEquipment && form.bloqueado && (
                    <div className="medical-span-two medical-equipo-fijo">
                      <span>{form.action === 'RECEPCION' ? 'Equipo que se recibe' : form.action === 'ENVIO' ? 'Equipo que se envía a reparación' : 'Equipo'}</span>
                      {(() => {
                        const equipo = todosEquipos.find((item) => String(item.id) === form.equipoId);
                        return equipo
                          ? <strong>{equipo.tipoNombre} · N° de serie {equipo.numeroSerie}{equipo.marca ? ` · ${equipo.marca}` : ''}{equipo.modelo ? ` ${equipo.modelo}` : ''}</strong>
                          : <strong>Equipo #{form.equipoId}</strong>;
                      })()}
                    </div>
                  )}
                  {needsEquipment && !form.bloqueado && (
                    <label>{form.action === 'RECEPCION' ? 'Equipo en reparación' : 'Equipo'}
                      <select required value={form.equipoId} onChange={(event) => setForm({ ...form, equipoId: event.target.value })}>
                        <option value="">Seleccionar equipo</option>{equipmentOptions.map((item) => <option key={item.id} value={item.id}>{item.tipoNombre} · {item.numeroSerie}</option>)}
                      </select>
                    </label>
                  )}
                  {['PREVENTIVO', 'RECEPCION'].includes(form.action) && (
                    <label>{form.action === 'RECEPCION' ? 'Fecha de recepción' : 'Fecha de realización'}<input required type="date" max={hoyIso()} value={form.fechaRealizacion} onChange={(event) => setForm({ ...form, fechaRealizacion: event.target.value })} /></label>
                  )}
                  {['ASIGNACION', 'RETIRO', 'ENVIO'].includes(form.action) && (
                    <label className="medical-span-two">Motivo<input required maxLength="500" value={form.motivo} onChange={(event) => setForm({ ...form, motivo: event.target.value })} /></label>
                  )}
                  <label>Responsable enfermero{form.action === 'PREVENTIVO' ? '' : ' (opcional)'}
                    <select required={form.action === 'PREVENTIVO'} value={form.responsableId} onChange={(event) => setForm({ ...form, responsableId: event.target.value })}>
                        <option value="">Seleccionar responsable</option>{responsables.map((item) => <option key={item.id} value={item.id}>{item.nombre}</option>)}
                    </select>
                  </label>
                  <label className="medical-span-two">Observaciones<textarea maxLength="4000" rows="3" value={form.observaciones} onChange={(event) => setForm({ ...form, observaciones: event.target.value })} /></label>
                </div>
              )}
              <footer>
                <button type="button" className="medical-button medical-button--secondary" onClick={() => setModal('')}>Cancelar</button>
                <button type="submit" className="medical-button" disabled={saving}>{saving ? 'Guardando…' : 'Confirmar'}</button>
              </footer>
            </form>
          </Modal>
      )}
    </div>
  );
}
