import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useControlMovilEstado } from '../context/ControlMovilEstadoContext';
import Sidebar from '../components/Sidebar';
import { guardiaService, incidenteService, inventarioService } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { fechaServidor } from '../utils/fechas';
import { reglas, validar, hayErrores, MENSAJE_REVISAR } from '../utils/validaciones';
import Modal from '../components/ui/Modal';
import { etiquetaEstado } from '../utils/estados';
import Button from '../components/ui/Button';
import EncabezadoSeccion from '../components/ui/EncabezadoSeccion';
import useEnVivo from '../hooks/useEnVivo';
import { etiquetaBaseMovil } from '../utils/moviles';

// ─── Constantes ───────────────────────────────────────────────────────────────

const ESTADO_LABELS = {
  PENDIENTE:  'Pendiente',
  PENDIENTE_REASIGNACION: 'Pendiente de reasignación',
  EN_PROCESO: 'En atención',
  RECHAZADO:  'Rechazado',
  FINALIZADO: 'Finalizado',
  CANCELADO: 'Cancelado',
};

// Colores de badge por estado y prioridad (tokens semánticos de styles/tokens.css)
const TONO = {
  warning: { background: 'var(--color-warning-soft)', color: 'var(--color-warning-strong)' },
  danger: { background: 'var(--color-danger-soft)', color: 'var(--color-danger-strong)' },
  info: { background: 'var(--color-info-soft)', color: 'var(--color-info-strong)' },
  success: { background: 'var(--color-success-soft)', color: 'var(--color-success-strong)' },
  neutral: { background: 'var(--color-surface-muted)', color: 'var(--color-text-secondary)' },
};

const ESTADO_COLORS = {
  PENDIENTE: TONO.warning,
  PENDIENTE_REASIGNACION: TONO.danger,
  EN_PROCESO: TONO.info,
  RECHAZADO: TONO.danger,
  FINALIZADO: TONO.success,
  CANCELADO: TONO.neutral,
};

const PRIORIDAD_COLORS = {
  ALTA: TONO.danger,
  MEDIA: TONO.warning,
  BAJA: TONO.neutral,
};

const PRIORIDADES = [
  { value: 'ALTA',  label: 'Alta' },
  { value: 'MEDIA', label: 'Media' },
  { value: 'BAJA',  label: 'Baja' },
];

// La edición no cambia a quién está asignado (eso se hace con "Reasignar").
const CAMPOS_EDITABLES = ['prioridad', 'ubicacion', 'motivo', 'pacienteNombre', 'pacienteDni', 'descripcion'];

const EMPTY_FORM = {
  guardiaId:      '',
  ubicacion:      '',
  motivo:         '',
  prioridad:      'MEDIA',
  pacienteNombre: '',
  pacienteDni:    '',
  descripcion:    '',
};

// ─── Componente principal ─────────────────────────────────────────────────────

const ESQUEMA_INCIDENTE = {
  guardiaId:      [reglas.requerido('Elegí a quién asignar el incidente.')],
  prioridad:      [reglas.requerido('Elegí la prioridad.')],
  ubicacion:      [reglas.requerido('La ubicación es obligatoria.'), reglas.conLetras, reglas.largoMaximo(255)],
  motivo:         [reglas.requerido('El motivo es obligatorio.'), reglas.conLetras, reglas.largoMaximo(255)],
  pacienteNombre: [reglas.nombrePersona, reglas.largoMaximo(255)],
  pacienteDni:    [reglas.dni],
  descripcion:    [reglas.conLetras, reglas.largoMaximo(2000)],
};

export default function Incidentes() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { aceptarBloqueado, excepcionEnUso } = useControlMovilEstado();
  const [incidentes, setIncidentes]     = useState([]);
  const [guardias, setGuardias]         = useState([]);
  const [atencionesDia, setAtencionesDia] = useState([]);
  const [form, setForm]                 = useState(EMPTY_FORM);
  const [erroresCampo, setErroresCampo] = useState({});
  const [loading, setLoading]           = useState(false);
  const [msg, setMsg]                   = useState('');
  const [error, setError]               = useState('');
  const [pendientesReasignacion, setPendientesReasignacion] = useState([]);
  const [incidenteRechazo, setIncidenteRechazo] = useState(null);
  const [motivoRechazo, setMotivoRechazo] = useState('');
  const [incidenteReasignar, setIncidenteReasignar] = useState(null);
  const [guardiaReasignacion, setGuardiaReasignacion] = useState('');
  const [incidenteCancelar, setIncidenteCancelar] = useState(null);
  const [motivoCancelacion, setMotivoCancelacion] = useState('');
  const [filtros, setFiltros] = useState(FILTROS_VACIOS);
  const [incidenteEditar, setIncidenteEditar] = useState(null);
  const [formEdicion, setFormEdicion] = useState({});
  const [erroresEdicion, setErroresEdicion] = useState({});
  // Despachador: sin guardia de despacho iniciada no puede registrar ni gestionar incidentes.
  // null = todavía no se sabe (no se bloquea la pantalla mientras carga).
  const [guardiaDespacho, setGuardiaDespacho] = useState(null);
  const sinGuardiaDespacho = user?.rol === 'DES' && guardiaDespacho === false;

  useEffect(() => { cargarDatos(); }, [user]);

  // ─── Carga de datos ─────────────────────────────────────────

  const cargarDatos = async () => {
    if (user?.rol === 'DES') {
      // Cada bloque se carga por separado: si uno falla, el resto de la pantalla sigue funcionando.
      const [gRes, sRes, pRes, mRes] = await Promise.allSettled([
        incidenteService.listarGuardias(),
        incidenteService.listarSeguimiento(),
        incidenteService.pendientesReasignacion(),
        guardiaService.listar(),
      ]);
      const fallas = [];
      if (mRes.status === 'fulfilled') {
        const mias = Array.isArray(mRes.value.data) ? mRes.value.data : [];
        setGuardiaDespacho(mias.some(g => g.estado === 'ACTIVA' && g.tipoGuardia === 'DESPACHO'));
      }
      if (gRes.status === 'fulfilled') setGuardias(Array.isArray(gRes.value.data) ? gRes.value.data : []);
      else fallas.push('las guardias disponibles');
      if (sRes.status === 'fulfilled') setIncidentes(Array.isArray(sRes.value.data) ? sRes.value.data : []);
      else fallas.push('el seguimiento de incidentes');
      if (pRes.status === 'fulfilled') setPendientesReasignacion(Array.isArray(pRes.value.data) ? pRes.value.data : []);
      else fallas.push('los pendientes de reasignación');
      if (fallas.length) mostrarError(`No se pudieron cargar ${fallas.join(', ')}. Intentá de nuevo.`);
      return;
    }

    // ENF / JEF
    try {
      const [asigRes, diaRes] = await Promise.all([
        incidenteService.listarAsignados(),
        incidenteService.atencionesDel(),
      ]);
      setIncidentes(Array.isArray(asigRes.data) ? asigRes.data : []);
      setAtencionesDia(Array.isArray(diaRes.data) ? diaRes.data : []);
    } catch {
      mostrarError('No se pudieron cargar los incidentes.');
    }
  };
  // Tiempo real: recarga cuando otro rol cambia estos datos, sin refrescar la página.
  useEnVivo(['incidentes', 'guardias', 'moviles'], () => { cargarDatos(); });

  const mostrarMsg   = (t) => { setMsg(t);   setTimeout(() => setMsg(''),   3500); };
  const mostrarError = (t) => { setError(t); setTimeout(() => setError(''), 4500); };

  // ─── Crear incidente (DES) ───────────────────────────────────

  const crearIncidente = async () => {
    setError('');
    const errores = validar(form, ESQUEMA_INCIDENTE);
    setErroresCampo(errores);
    if (hayErrores(errores)) { mostrarError(MENSAJE_REVISAR); return; }

    setLoading(true);
    try {
      await incidenteService.crear({
        ...form,
        guardiaId: Number(form.guardiaId),
      });
      mostrarMsg('Incidente creado y asignado correctamente');
      setForm(EMPTY_FORM);
      setErroresCampo({});
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'Error al crear el incidente');
    } finally {
      setLoading(false);
    }
  };

  // ─── Cambiar estado (ENF) ────────────────────────────────────

  const cambiarEstado = async (id, estado) => {
    setLoading(true);
    try {
      await incidenteService.cambiarEstado(id, estado);
      if (estado === 'FINALIZADO' && user?.rol === 'ENF') {
        // Terminada la atención, el control del móvil es obligatorio antes de aceptar otro incidente
        const { data } = await inventarioService.estadoControlGuardia().catch(() => ({ data: null }));
        window.dispatchEvent(new Event('sigem:control-movil-actualizado'));
        if (data?.guardiaActiva && !data?.controlCompletado) {
          navigate('/control-movil', { state: { avisoControl: 'Terminaste la atención. Completá el control del móvil antes de aceptar otro incidente.' } });
          return;
        }
      }
      mostrarMsg(`Incidente ${ESTADO_LABELS[estado].toLowerCase()}`);
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'Error al actualizar el incidente');
    } finally {
      setLoading(false);
    }
  };

  const marcarLlegada = async (id) => {
    setLoading(true);
    try {
      await incidenteService.marcarLlegada(id);
      mostrarMsg('Llegada al lugar registrada correctamente.');
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'No se pudo registrar la llegada al lugar.');
    } finally {
      setLoading(false);
    }
  };

  const abrirRechazo = (incidente) => {
    setIncidenteRechazo(incidente);
    setMotivoRechazo('');
  };

  const rechazarIncidente = async () => {
    const motivo = motivoRechazo.trim();
    if (motivo.length < 10) {
      mostrarError('El motivo de rechazo debe tener al menos 10 caracteres.');
      return;
    }
    setLoading(true);
    try {
      await incidenteService.rechazar(incidenteRechazo.id, motivo);
      mostrarMsg('Incidente rechazado y enviado a reasignación.');
      setIncidenteRechazo(null);
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'No se pudo rechazar el incidente.');
    } finally {
      setLoading(false);
    }
  };

  const abrirReasignacion = (incidente) => {
    setIncidenteReasignar(incidente);
    setGuardiaReasignacion('');
  };

  const reasignarIncidente = async () => {
    if (!guardiaReasignacion) {
      mostrarError('Debe seleccionar una guardia activa para reasignar el incidente.');
      return;
    }
    setLoading(true);
    try {
      await incidenteService.reasignar(incidenteReasignar.id, Number(guardiaReasignacion));
      mostrarMsg('Incidente reasignado correctamente.');
      setIncidenteReasignar(null);
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'No se pudo reasignar el incidente.');
    } finally {
      setLoading(false);
    }
  };

  const abrirCancelacion = (incidente) => {
    setIncidenteCancelar(incidente);
    setMotivoCancelacion('');
  };

  const abrirEdicion = (inc) => {
    setIncidenteEditar(inc);
    setErroresEdicion({});
    setFormEdicion(Object.fromEntries(CAMPOS_EDITABLES.map(c => [c, inc[c] ?? ''])));
  };

  const guardarEdicion = async () => {
    const esquema = Object.fromEntries(CAMPOS_EDITABLES.map(c => [c, ESQUEMA_INCIDENTE[c]]));
    const errores = validar(formEdicion, esquema);
    setErroresEdicion(errores);
    if (hayErrores(errores)) {
      mostrarError(MENSAJE_REVISAR);
      return;
    }
    setLoading(true);
    try {
      await incidenteService.editar(incidenteEditar.id, {
        ...formEdicion,
        ubicacion: formEdicion.ubicacion.trim(),
        motivo: formEdicion.motivo.trim(),
        pacienteNombre: formEdicion.pacienteNombre.trim(),
        pacienteDni: formEdicion.pacienteDni.trim(),
      });
      mostrarMsg(`Incidente #${numeroDe(incidenteEditar)} actualizado.`);
      setIncidenteEditar(null);
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'No se pudo editar el incidente.');
    } finally {
      setLoading(false);
    }
  };

  const cancelarIncidente = async () => {
    const motivo = motivoCancelacion.trim();
    if (!motivo) {
      mostrarError('El motivo de cancelación es obligatorio.');
      return;
    }
    setLoading(true);
    try {
      await incidenteService.cancelar(incidenteCancelar.id, motivo);
      mostrarMsg('Incidente cancelado correctamente.');
      setIncidenteCancelar(null);
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'No se pudo cancelar el incidente.');
    } finally {
      setLoading(false);
    }
  };

  // ─── Helpers para la tabla ENF ───────────────────────────────

  // Dado el estado actual del incidente, qué acciones puede hacer el enfermero
  const accionesDisponibles = (estado) => {
    if (estado === 'PENDIENTE')  return ['EN_PROCESO', 'RECHAZAR'];
    if (estado === 'EN_PROCESO') return ['FINALIZADO'];
    return [];
  };

  // ─── Render ──────────────────────────────────────────────────

  return (
    <div style={S.page}>
      <Sidebar />
      <main style={S.main}>

        <EncabezadoSeccion
          antetitulo={user?.rol === 'DES' ? 'Despacho' : 'Atención'}
          titulo={user?.rol === 'DES' ? 'Gestión de incidentes' : 'Mis incidentes'}
          descripcion={user?.rol === 'DES'
            ? 'Registrá y asigná incidentes a enfermeros que estén de guardia.'
            : 'Atenciones asignadas desde UGL. Aceptá, rechazá o finalizá cada una.'}
        />

        {msg   && <div style={S.msgBar}>{msg}</div>}
        {error && <div style={S.errorBar}>{error}</div>}

        {/* ══════════════════════════════════════════════════════
            VISTA DESPACHADOR (DES)
        ══════════════════════════════════════════════════════ */}
        {user?.rol === 'DES' && (
          <>
            {sinGuardiaDespacho && (
              <div style={S.warnBar} role="alert">
                <strong>Iniciá tu guardia de despacho para registrar o gestionar incidentes.</strong>{' '}
                Mientras no la inicies podés ver el seguimiento, pero no crear, editar, reasignar ni cancelar.{' '}
                <Link to="/guardias" style={S.warnLink}>Ir a Guardia</Link>
              </div>
            )}
            {/* ── Formulario nuevo incidente ── */}
            <section style={S.card}>
              <fieldset disabled={sinGuardiaDespacho} style={S.fieldsetLimpio}>
              <h2 style={S.sectionTitle}>Nuevo incidente</h2>

              <div style={S.grid2}>

                {/* Asignar a (guardia activa) */}
                <Field label="Asignar a: *" error={erroresCampo.guardiaId}>
                  <select
                    style={S.input}
                    className={erroresCampo.guardiaId ? 'campo-invalido' : undefined}
                    aria-invalid={Boolean(erroresCampo.guardiaId)}
                    value={form.guardiaId}
                    onChange={e => setForm({ ...form, guardiaId: e.target.value })}
                  >
                    <option value="">Seleccioná una base operativa</option>
                    {guardias.map(g => (
                      <option key={g.id} value={g.id}>
                        {etiquetaBaseMovil(g.movil)} — {g.enfermero?.nombre} {g.enfermero?.apellido}
                      </option>
                    ))}
                  </select>
                </Field>

                {/* Prioridad */}
                <Field label="Prioridad *" error={erroresCampo.prioridad}>
                  <select
                    style={S.input}
                    className={erroresCampo.prioridad ? 'campo-invalido' : undefined}
                    aria-invalid={Boolean(erroresCampo.prioridad)}
                    value={form.prioridad}
                    onChange={e => setForm({ ...form, prioridad: e.target.value })}
                  >
                    {PRIORIDADES.map(p => (
                      <option key={p.value} value={p.value}>{p.label}</option>
                    ))}
                  </select>
                </Field>

                {/* Ubicación */}
                <Field label="Ubicación *" error={erroresCampo.ubicacion}>
                  <input
                    style={S.input}
                    className={erroresCampo.ubicacion ? 'campo-invalido' : undefined}
                    aria-invalid={Boolean(erroresCampo.ubicacion)}
                    value={form.ubicacion}
                    onChange={e => setForm({ ...form, ubicacion: e.target.value })}
                    placeholder="Ej: Av. Córdoba 1234"
                  />
                </Field>

                {/* Motivo */}
                <Field label="Motivo *" error={erroresCampo.motivo}>
                  <input
                    style={S.input}
                    className={erroresCampo.motivo ? 'campo-invalido' : undefined}
                    aria-invalid={Boolean(erroresCampo.motivo)}
                    value={form.motivo}
                    onChange={e => setForm({ ...form, motivo: e.target.value })}
                    placeholder="Ej: Dolor torácico"
                  />
                </Field>

                {/* Nombre del paciente */}
                <Field label="Nombre del paciente" error={erroresCampo.pacienteNombre}>
                  <input
                    style={S.input}
                    className={erroresCampo.pacienteNombre ? 'campo-invalido' : undefined}
                    aria-invalid={Boolean(erroresCampo.pacienteNombre)}
                    value={form.pacienteNombre}
                    onChange={e => setForm({ ...form, pacienteNombre: e.target.value })}
                    placeholder="Ej: Juan Pérez"
                  />
                </Field>

                {/* DNI del paciente */}
                <Field label="DNI del paciente" error={erroresCampo.pacienteDni}>
                  <input
                    style={S.input}
                    className={erroresCampo.pacienteDni ? 'campo-invalido' : undefined}
                    aria-invalid={Boolean(erroresCampo.pacienteDni)}
                    value={form.pacienteDni}
                    onChange={e => setForm({ ...form, pacienteDni: e.target.value })}
                    placeholder="Ej: 12345678"
                  />
                </Field>

              </div>

              {/* Detalles ubicación (no obligatorio) */}
              <Field label="Detalles ubicación" error={erroresCampo.descripcion}>
                <textarea
                  style={{ ...S.input, minHeight: '80px', resize: 'vertical' }}
                  className={erroresCampo.descripcion ? 'campo-invalido' : undefined}
                  aria-invalid={Boolean(erroresCampo.descripcion)}
                  value={form.descripcion}
                  onChange={e => setForm({ ...form, descripcion: e.target.value })}
                  placeholder="Referencias, piso, detalles del lugar..."
                />
              </Field>

              <div style={{ marginTop: '20px' }}>
                <button style={S.btnPrimary} onClick={crearIncidente} disabled={loading || sinGuardiaDespacho}>
                  {loading ? 'Guardando...' : 'Crear incidente'}
                </button>
              </div>
              </fieldset>
            </section>

            {/* ── Tabla de seguimiento ── */}
            <section style={S.card}>
              <h2 style={S.sectionTitle}>Seguimiento de incidentes</h2>
              {pendientesReasignacion.length > 0 && (
                <section style={S.urgentSection}>
                  <h3 style={S.urgentTitle}>Incidentes pendientes de reasignación</h3>
                  {pendientesReasignacion.map(incidente => (
                    <div key={incidente.id} style={S.urgentItem}>
                      <div>
                        <strong>Incidente #{numeroDe(incidente)}: {incidente.motivo}</strong>
                        <div>{incidente.ubicacion}</div>
                        <div><b>{incidente.tipoUltimaDevolucion === 'FIN_DE_TURNO' ? 'Devuelto por fin de turno:' : 'Motivo del rechazo:'}</b> {incidente.motivoUltimoRechazo || 'No informado'}</div>
                      </div>
                      <button style={S.btnUrgent} disabled={sinGuardiaDespacho} onClick={() => abrirReasignacion(incidente)}>
                        Reasignar ahora
                      </button>
                    </div>
                  ))}
                </section>
              )}
              <FiltrosSeguimiento incidentes={incidentes} filtros={filtros} onChange={setFiltros} />
              <TableSeguimiento incidentes={filtrarSeguimiento(incidentes, filtros)} onEditar={abrirEdicion} onReasignar={abrirReasignacion} onCancelar={abrirCancelacion} bloqueado={sinGuardiaDespacho} />
            </section>
          </>
        )}

        {/* ══════════════════════════════════════════════════════
            VISTA ENFERMERO (ENF / JEF)
        ══════════════════════════════════════════════════════ */}
        {(user?.rol === 'ENF' || user?.rol === 'JEF') && (
          <>
            {/* ── Incidentes activos (pendientes / en proceso) ── */}
            <section style={S.card}>
              <h2 style={S.sectionTitle}>Atenciones activas</h2>
              {user?.rol === 'ENF' && aceptarBloqueado && (
                <div className="aviso-control-incidente" role="status">
                  <strong>Para aceptar incidentes completá el control del móvil.</strong>
                  {excepcionEnUso ? (
                    <span>
                      La excepción que registraste ya se usó para el incidente en curso. Para aceptar otro, completá el{' '}
                      <Link to="/control-movil">control del móvil</Link>.
                    </span>
                  ) : (
                    <span>
                      Si no llegás a hacerlo, registrá una excepción con el motivo en{' '}
                      <Link to="/inventario">Inventario del móvil</Link>. Vale para un solo incidente y, después de atenderlo,
                      vas a tener que completar el <Link to="/control-movil">control del móvil</Link>.
                    </span>
                  )}
                </div>
              )}

              {incidentes.filter(i =>
                i.estado === 'PENDIENTE' || i.estado === 'EN_PROCESO'
              ).length === 0 ? (
                <p style={S.emptyText}>No tenés atenciones pendientes en este momento.</p>
              ) : (
                <div style={S.cardGrid}>
                  {incidentes
                    .filter(i => i.estado === 'PENDIENTE' || i.estado === 'EN_PROCESO')
                    .map(inc => (
                      <IncidenteCard
                        key={inc.id}
                        inc={inc}
                        acciones={accionesDisponibles(inc.estado)}
                        onAccion={cambiarEstado}
                        onLlegada={marcarLlegada}
                        onRechazar={abrirRechazo}
                        loading={loading}
                        aceptarBloqueado={user?.rol === 'ENF' && aceptarBloqueado}
                      />
                    ))}
                </div>
              )}
            </section>

            {/* ── Atenciones del día ── */}
            <section style={S.card}>
              <h2 style={S.sectionTitle}>
                Atenciones de hoy
                <span style={S.countBadge}>{atencionesDia.length}</span>
              </h2>

              {atencionesDia.length === 0 ? (
                <p style={S.emptyText}>No hay atenciones registradas hoy.</p>
              ) : (
                <div style={{ overflowX: 'auto' }}>
                  <table className="tabla-apilable" style={S.table}>
                    <thead>
                      <tr>
                        {['#','Ubicación','Motivo','Paciente','Prioridad','Estado','Hora'].map(h => (
                          <th key={h} style={S.th}>{h}</th>
                        ))}
                      </tr>
                    </thead>
                    <tbody>
                      {atencionesDia.map(inc => {
                        const ec  = ESTADO_COLORS[inc.estado]   || {};
                        const pc  = PRIORIDAD_COLORS[inc.prioridad] || {};
                        return (
                          <tr key={inc.id}>
                            <td style={S.td}>{numeroDe(inc)}</td>
                            <td style={S.td}>{inc.ubicacion || '-'}</td>
                            <td style={S.td}>{inc.motivo    || '-'}</td>
                            <td style={S.td}>{inc.pacienteNombre || '-'}</td>
                            <td style={S.td}>
                              <span style={{ ...S.badge, ...pc }}>
                                {etiquetaEstado(inc.prioridad)}
                              </span>
                            </td>
                            <td style={S.td}>
                              <span style={{ ...S.badge, ...ec }}>
                                {ESTADO_LABELS[inc.estado] || inc.estado}
                              </span>
                            </td>
                            <td style={S.td}>
                              {fechaServidor(inc.fechaAsignacion).toLocaleTimeString('es-AR', {
                                hour: '2-digit', minute: '2-digit'
                              })}
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
              )}
            </section>
          </>
        )}

      </main>
      {incidenteRechazo && (
        <Modal open sinMarco onClose={() => setIncidenteRechazo(null)} panelStyle={S.modal} etiqueta="Rechazar incidente">
            <h2 style={S.modalTitle}>Rechazar incidente #{numeroDe(incidenteRechazo)}</h2>
            <p style={S.modalText}>El motivo es obligatorio y será enviado al despachador.</p>
            <textarea
              autoFocus
              value={motivoRechazo}
              onChange={e => setMotivoRechazo(e.target.value)}
              placeholder="Indicá por qué no podés atender este incidente..."
              style={{ ...S.input, minHeight: '120px', resize: 'vertical' }}
            />
            <div style={S.modalActions}>
              <button style={S.btnCancel} onClick={() => setIncidenteRechazo(null)}>Cancelar</button>
              <button style={S.btnDanger} disabled={loading || motivoRechazo.trim().length < 10} onClick={rechazarIncidente}>
                Confirmar rechazo
              </button>
            </div>
          </Modal>
      )}

      {incidenteReasignar && (
        <Modal open sinMarco onClose={() => setIncidenteReasignar(null)} panelStyle={S.modal} etiqueta="Reasignar incidente">
            <h2 style={S.modalTitle}>Reasignar incidente #{numeroDe(incidenteReasignar)}</h2>
            <p style={S.modalText}>Seleccioná la guardia activa que continuará la atención.</p>
            <select style={S.input} value={guardiaReasignacion} onChange={e => setGuardiaReasignacion(e.target.value)}>
              <option value="">Seleccioná una guardia activa</option>
              {guardias.map(guardia => (
                <option key={guardia.id} value={guardia.id}>
                  {etiquetaBaseMovil(guardia.movil)} — {guardia.enfermero?.nombre} {guardia.enfermero?.apellido}
                </option>
              ))}
            </select>
            <div style={S.modalActions}>
              <button style={S.btnCancel} onClick={() => setIncidenteReasignar(null)}>Cancelar</button>
              <button style={S.btnPrimary} disabled={loading || !guardiaReasignacion} onClick={reasignarIncidente}>
                Confirmar reasignación
              </button>
            </div>
          </Modal>
      )}

      {incidenteEditar && (
        <Modal open sinMarco onClose={() => setIncidenteEditar(null)} panelStyle={{ ...S.modal, width: 'min(40rem, 100%)' }} etiquetadoPor="titulo-editar-incidente">
            <h2 id="titulo-editar-incidente" style={S.modalTitle}>Editar incidente #{numeroDe(incidenteEditar)}</h2>
            <p style={S.modalText}>La asignación no cambia: para asignarlo a otro móvil usá "Reasignar".</p>
            <div style={S.grid2}>
              <Field label="Prioridad *" error={erroresEdicion.prioridad}>
                <select
                  style={S.input}
                  className={erroresEdicion.prioridad ? 'campo-invalido' : undefined}
                  value={formEdicion.prioridad}
                  onChange={e => setFormEdicion({ ...formEdicion, prioridad: e.target.value })}
                >
                  {PRIORIDADES.map(p => <option key={p.value} value={p.value}>{p.label}</option>)}
                </select>
              </Field>
              {[
                ['ubicacion', 'Ubicación *'],
                ['motivo', 'Motivo *'],
                ['pacienteNombre', 'Nombre del paciente'],
                ['pacienteDni', 'DNI del paciente'],
              ].map(([campo, etiqueta]) => (
                <Field key={campo} label={etiqueta} error={erroresEdicion[campo]}>
                  <input
                    style={S.input}
                    className={erroresEdicion[campo] ? 'campo-invalido' : undefined}
                    aria-invalid={Boolean(erroresEdicion[campo])}
                    value={formEdicion[campo]}
                    onChange={e => setFormEdicion({ ...formEdicion, [campo]: e.target.value })}
                  />
                </Field>
              ))}
            </div>
            <Field label="Detalles ubicación" error={erroresEdicion.descripcion}>
              <textarea
                style={{ ...S.input, minHeight: '80px', resize: 'vertical' }}
                className={erroresEdicion.descripcion ? 'campo-invalido' : undefined}
                value={formEdicion.descripcion}
                onChange={e => setFormEdicion({ ...formEdicion, descripcion: e.target.value })}
              />
            </Field>
            <div style={S.modalActions}>
              <button style={S.btnCancel} onClick={() => setIncidenteEditar(null)}>Volver</button>
              <button style={S.btnPrimary} disabled={loading} onClick={guardarEdicion}>Guardar cambios</button>
            </div>
          </Modal>
      )}

      {incidenteCancelar && (
        <Modal open sinMarco onClose={() => setIncidenteCancelar(null)} panelStyle={S.modal} etiqueta="Cancelar incidente">
            <h2 style={S.modalTitle}>Cancelar incidente #{numeroDe(incidenteCancelar)}</h2>
            <p style={S.modalText}>El motivo de cancelación es obligatorio y será informado al enfermero asignado.</p>
            <textarea
              autoFocus
              value={motivoCancelacion}
              onChange={e => setMotivoCancelacion(e.target.value)}
              placeholder="Indicá el motivo de la cancelación..."
              style={{ ...S.input, minHeight: '120px', resize: 'vertical' }}
            />
            <div style={S.modalActions}>
              <button style={S.btnCancel} onClick={() => setIncidenteCancelar(null)}>Volver</button>
              <button style={S.btnDanger} disabled={loading || !motivoCancelacion.trim()} onClick={cancelarIncidente}>
                Confirmar cancelación
              </button>
            </div>
          </Modal>
      )}
    </div>
  );
}

// ─── Sub-componente: tarjeta de incidente activo (ENF) ────────────────────────

function IncidenteCard({ inc, acciones, onAccion, onLlegada, onRechazar, loading, aceptarBloqueado = false }) {
  const ec = ESTADO_COLORS[inc.estado]    || {};
  const pc = PRIORIDAD_COLORS[inc.prioridad] || {};

  return (
    <div style={SC.card}>
      {/* Header de la tarjeta */}
      <div style={SC.cardHeader}>
        <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
          <span style={{ ...SC.badge, ...pc }}>{etiquetaEstado(inc.prioridad)}</span>
          <span style={{ ...SC.badge, ...ec }}>{ESTADO_LABELS[inc.estado]}</span>
          {inc.estado === 'EN_PROCESO' && !inc.fechaLlegadaLugar && (
            <span style={{ ...SC.badge, background: 'var(--color-info-soft)', color: 'var(--color-info)' }}>
              En camino
            </span>
          )}
          {inc.estado === 'EN_PROCESO' && inc.fechaLlegadaLugar && (
            <span style={{ ...SC.badge, background: 'var(--color-success-soft)', color: 'var(--color-success)' }}>
              En el lugar
            </span>
          )}
        </div>
        <span style={SC.idTag}>#{numeroDe(inc)}</span>
      </div>

      {/* Datos del incidente */}
      <div style={SC.cardBody}>
        <DataRow icon="📍" label="Ubicación"  value={inc.ubicacion      || '—'} />
        <DataRow icon="🔖" label="Motivo"     value={inc.motivo         || '—'} />
        <DataRow icon="👤" label="Paciente"   value={inc.pacienteNombre || '—'} />
        <DataRow icon="🚑" label="Móvil"
          value={inc.movil
            ? `${inc.movil.patente} (${inc.movil.numeroInterno})`
            : '—'} />
        {inc.descripcion && (
          <DataRow icon="📝" label="Detalles" value={inc.descripcion} />
        )}
      </div>

      {/* Acciones */}
      {acciones.length > 0 && (
        <div style={SC.cardActions}>
          {inc.estado === 'EN_PROCESO' && !inc.fechaLlegadaLugar && (
            <button
              style={{ ...SC.btn, background: 'var(--color-info-soft)', color: 'var(--color-info)' }}
              disabled={loading}
              onClick={() => onLlegada(inc.id)}
            >
              Marcar llegada al lugar
            </button>
          )}
          {acciones.includes('EN_PROCESO') && (
            <button
              style={{ ...SC.btn, background: 'var(--color-info)', color: 'var(--color-on-primary)' }}
              disabled={loading || aceptarBloqueado}
              title={aceptarBloqueado ? 'Completá el control del móvil o registrá una excepción para aceptar' : undefined}
              onClick={() => onAccion(inc.id, 'EN_PROCESO')}
            >
              Aceptar
            </button>
          )}
          {acciones.includes('RECHAZAR') && (
            <button
              style={{ ...SC.btn, background: 'var(--color-danger-soft)', color: 'var(--color-danger)' }}
              disabled={loading}
              onClick={() => onRechazar(inc)}
            >
              Rechazar
            </button>
          )}
          {acciones.includes('FINALIZADO') && (
            <button
              style={{ ...SC.btn, background: 'var(--color-success)', color: 'var(--color-on-primary)' }}
              disabled={loading}
              onClick={() => onAccion(inc.id, 'FINALIZADO')}
            >
              Finalizar
            </button>
          )}
        </div>
      )}
    </div>
  );
}

function DataRow({ icon, label, value }) {
  return (
    <div style={{ display: 'flex', gap: '8px', padding: '5px 0', fontSize: '13px' }}>
      <span>{icon}</span>
      <span style={{ color: 'var(--color-text-muted)', minWidth: '70px' }}>{label}:</span>
      <span style={{ color: 'var(--color-text-primary)', fontWeight: '500', flex: 1 }}>{value}</span>
    </div>
  );
}

// ─── Sub-componente: tabla de seguimiento (DES) ───────────────────────────────

/** Número de incidente que ven todos los roles (el mismo de las notificaciones); el id interno solo si falta. */
const numeroDe = (inc) => inc?.numeroIncidente ?? inc?.id;

const FILTROS_VACIOS = { estado: '', prioridad: '', asignado: '', movil: '' };
const ESTADOS_ACTIVOS = ['PENDIENTE', 'PENDIENTE_REASIGNACION', 'EN_PROCESO'];
const esCerrado = (inc) => inc.estado === 'FINALIZADO' || inc.estado === 'CANCELADO';

function filtrarSeguimiento(incidentes, filtros) {
  return incidentes.filter(inc =>
    (!filtros.estado
      || (filtros.estado === 'ACTIVOS' ? ESTADOS_ACTIVOS.includes(inc.estado) : inc.estado === filtros.estado))
    && (!filtros.prioridad || inc.prioridad === filtros.prioridad)
    && (!filtros.asignado || String(inc.asignadoA?.id ?? '') === filtros.asignado)
    && (!filtros.movil || String(inc.movil?.id ?? '') === filtros.movil));
}

function opcionesUnicas(incidentes, obtener) {
  const mapa = new Map();
  incidentes.forEach(inc => {
    const opcion = obtener(inc);
    if (opcion && !mapa.has(opcion.value)) mapa.set(opcion.value, opcion);
  });
  return [...mapa.values()].sort((a, b) => a.label.localeCompare(b.label, 'es'));
}

function FiltrosSeguimiento({ incidentes, filtros, onChange }) {
  const asignados = opcionesUnicas(incidentes, inc => inc.asignadoA && {
    value: String(inc.asignadoA.id), label: `${inc.asignadoA.nombre} ${inc.asignadoA.apellido}`,
  });
  const moviles = opcionesUnicas(incidentes, inc => inc.movil && {
    value: String(inc.movil.id), label: `${inc.movil.patente} (${inc.movil.numeroInterno})`,
  });
  const activos = Object.values(filtros).some(Boolean);
  const cambiar = (campo) => (e) => onChange({ ...filtros, [campo]: e.target.value });
  return (
    <div style={S.filtrosBar} role="search" aria-label="Filtros de seguimiento">
      <label style={S.filtroCampo}>Estado
        <select style={S.filtroSelect} value={filtros.estado} onChange={cambiar('estado')}>
          <option value="">Todos</option>
          <option value="ACTIVOS">Activos (sin cerrar)</option>
          {Object.entries(ESTADO_LABELS).map(([valor, etiqueta]) => <option key={valor} value={valor}>{etiqueta}</option>)}
        </select>
      </label>
      <label style={S.filtroCampo}>Prioridad
        <select style={S.filtroSelect} value={filtros.prioridad} onChange={cambiar('prioridad')}>
          <option value="">Todas</option>
          <option value="ALTA">Alta</option>
          <option value="MEDIA">Media</option>
          <option value="BAJA">Baja</option>
        </select>
      </label>
      <label style={S.filtroCampo}>Asignado a
        <select style={S.filtroSelect} value={filtros.asignado} onChange={cambiar('asignado')}>
          <option value="">Todos</option>
          {asignados.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
        </select>
      </label>
      <label style={S.filtroCampo}>Móvil
        <select style={S.filtroSelect} value={filtros.movil} onChange={cambiar('movil')}>
          <option value="">Todos</option>
          {moviles.map(o => <option key={o.value} value={o.value}>{o.label}</option>)}
        </select>
      </label>
      <button type="button" style={S.filtroLimpiar} onClick={() => onChange(FILTROS_VACIOS)} disabled={!activos}>
        Limpiar filtros
      </button>
    </div>
  );
}

function TableSeguimiento({ incidentes, onEditar, onReasignar, onCancelar, bloqueado = false }) {
  if (incidentes.length === 0) {
    return <p style={S.emptyText}>No hay incidentes que coincidan con los filtros.</p>;
  }
  return (
    <div style={{ overflowX: 'auto' }}>
      <table className="tabla-apilable" style={S.table}>
        <thead>
          <tr>
            {['#','Ubicación','Motivo','Asignado a','Móvil','Prioridad','Estado','Paciente','Asignación','Acción'].map(h => (
              <th
                key={h}
                className={h === 'Ubicación' || h === 'Motivo' ? 'text-left px-4 py-3' : 'text-center px-4 py-3'}
                style={S.th}
              >
                {h}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {incidentes.map(inc => {
            const ec = ESTADO_COLORS[inc.estado]       || {};
            const pc = PRIORIDAD_COLORS[inc.prioridad] || {};
            return (
              <tr
                key={inc.id}
                className={inc.estado === 'CANCELADO' ? 'bg-red-50' : 'bg-white hover:bg-gray-50'}
              >
                <td className="text-center align-middle px-4 py-3" style={S.td}>{numeroDe(inc)}</td>
                <td className="text-left align-middle px-4 py-3" style={S.td}>{inc.ubicacion || '-'}</td>
                <td className="text-left align-middle px-4 py-3" style={S.td}>{inc.motivo    || '-'}</td>
                <td className="text-center align-middle px-4 py-3" style={S.td}>
                  {inc.asignadoA
                    ? `${inc.asignadoA.nombre} ${inc.asignadoA.apellido}`
                    : '-'}
                </td>
                <td className="text-center align-middle px-4 py-3" style={S.td}>
                  {inc.movil
                    ? `${inc.movil.patente} (${inc.movil.numeroInterno})`
                    : '-'}
                </td>
                <td style={S.td}>
                  <span style={{ ...S.badge, ...pc }}>{etiquetaEstado(inc.prioridad)}</span>
                </td>
                <td className="text-center align-middle px-4 py-3" style={S.td}>
                  <span style={{ ...S.badge, ...ec }}>
                    {ESTADO_LABELS[inc.estado] || inc.estado}
                  </span>
                  {inc.estado === 'EN_PROCESO' && (
                    <span style={{
                      ...S.badge,
                      ...(inc.fechaLlegadaLugar
                        ? { background: 'var(--color-success-soft)', color: 'var(--color-success)' }
                        : { background: 'var(--color-info-soft)', color: 'var(--color-info)' }),
                      marginTop: '5px',
                    }}>
                      {inc.fechaLlegadaLugar ? 'En el lugar' : 'En camino'}
                    </span>
                  )}
                </td>
                <td className="text-center align-middle px-4 py-3" style={S.td}>{inc.pacienteNombre || '-'}</td>
                <td className="text-center align-middle px-4 py-3" style={S.td}>
                  {fechaServidor(inc.fechaAsignacion).toLocaleString('es-AR')}
                </td>
                <td className="text-center align-middle px-4 py-3" style={{ ...S.td, textAlign: 'center' }}>
                  <div style={S.accionesFila}>
                  {!esCerrado(inc) && (
                    <Button size="sm" variant="secondary" disabled={bloqueado} title="Editar los datos del incidente" onClick={() => onEditar(inc)}>
                      Editar
                    </Button>
                  )}
                  {(inc.estado === 'PENDIENTE'
                    || inc.estado === 'PENDIENTE_REASIGNACION'
                    || inc.estado === 'EN_PROCESO') && (
                    <Button
                      size="sm"
                      variant="secondary"
                      disabled={bloqueado || (inc.estado === 'EN_PROCESO' && Boolean(inc.fechaLlegadaLugar))}
                      title={inc.estado === 'EN_PROCESO' && inc.fechaLlegadaLugar
                        ? 'El enfermero ya llegó al lugar' : 'Reasignar incidente'}
                      onClick={() => onReasignar(inc)}
                    >
                      Reasignar
                    </Button>
                  )}
                  {(inc.estado === 'PENDIENTE'
                    || inc.estado === 'PENDIENTE_REASIGNACION'
                    || inc.estado === 'EN_PROCESO') && (
                    <Button size="sm" variant="danger-ghost" disabled={bloqueado} onClick={() => onCancelar(inc)}>
                      Cancelar
                    </Button>
                  )}
                  </div>
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

// ─── Sub-componente Field ─────────────────────────────────────────────────────

function Field({ label, error, children }) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
      <label style={{ fontSize: '13px', fontWeight: '600', color: 'var(--color-text-primary)' }}>{label}</label>
      {children}
      {error && <small className="campo-error" role="alert">{error}</small>}
    </div>
  );
}

// ─── Estilos principales ──────────────────────────────────────────────────────

const S = {
  filtrosBar:   { display: "flex", flexWrap: "wrap", alignItems: "flex-end", gap: "12px", marginBottom: "14px" },
  filtroCampo:  { display: "flex", flexDirection: "column", gap: "4px", fontSize: "12px", fontWeight: "600", color: "var(--color-primary-strong)" },
  filtroSelect: { minWidth: "160px", border: "1.5px solid var(--color-border)", borderRadius: "8px", padding: "7px 10px", fontSize: "13px", background: "var(--color-surface)" },
  filtroLimpiar:{ background: "var(--color-surface-hover)", color: "var(--color-primary-strong)", border: "1px solid var(--color-border)", borderRadius: "8px", padding: "8px 12px", cursor: "pointer", fontSize: "12px" },
  page:       { display: 'flex', minHeight: '100vh', },
  main:       { flex: 1, background: 'var(--color-surface-hover)', padding: '20px' },
  header:     { marginBottom: '16px' },
  h1:         { fontSize: '28px', margin: 0, color: 'var(--color-primary-strong)', fontWeight: '700' },
  sub:        { color: 'var(--color-text-muted)', marginTop: '6px', fontSize: '14px' },
  card:       { background: 'var(--color-surface)', borderRadius: '16px', padding: '20px', marginBottom: '18px', boxShadow: '0 4px 16px rgba(0,0,0,0.06)' },
  sectionTitle:{ fontSize: '16px', fontWeight: '700', marginBottom: '18px', color: 'var(--color-primary-strong)', display: 'flex', alignItems: 'center', gap: '10px' },
  countBadge: { background: 'var(--color-primary)', color: 'var(--color-on-primary)', borderRadius: '20px', padding: '2px 10px', fontSize: '13px', fontWeight: '700' },
  grid2:      { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '16px', marginBottom: '16px' },
  input:      { width: '100%', border: '1.5px solid var(--color-border)', borderRadius: '10px', padding: '11px 14px', fontSize: '14px', color: 'var(--color-text-primary)', outline: 'none', background: 'var(--color-surface)', boxSizing: 'border-box' },
  btnPrimary: { background: 'var(--color-primary-strong)', color: 'var(--color-on-primary)', border: 'none', borderRadius: '10px', padding: '12px 24px', cursor: 'pointer', fontWeight: '700', fontSize: '14px' },
  btnSecondary: { borderRadius: '10px', padding: '12px 24px', cursor: 'pointer', fontWeight: '700', fontSize: '14px' },
  table:      { width: '100%', minWidth: '960px', borderCollapse: 'collapse' },
  accionesFila: { display: 'flex', flexWrap: 'wrap', justifyContent: 'center', gap: '6px' },
  th:         { textAlign: 'left', padding: '11px 12px', borderBottom: '2px solid var(--color-surface-muted)', color: 'var(--color-text-primary)', fontSize: '13px', fontWeight: '700', whiteSpace: 'normal' },
  td:         { padding: '11px 12px', borderBottom: '1px solid var(--color-page-bg)', color: 'var(--color-text-primary)', fontSize: '13px', verticalAlign: 'middle', whiteSpace: 'normal', overflowWrap: 'break-word' },
  badge:      { display: 'inline-flex', alignItems: 'center', padding: '3px 10px', borderRadius: 'var(--radius-pill)', fontSize: 'var(--font-size-xs)', fontWeight: 700, whiteSpace: 'nowrap', lineHeight: 1.3 },
  emptyText:  { color: 'var(--color-text-muted)', fontSize: '14px', textAlign: 'center', padding: '24px 0' },
  msgBar:     { background: 'var(--color-success-soft)', border: '1px solid var(--color-success-soft)', color: 'var(--color-success-strong)', borderRadius: '12px', padding: '11px 14px', marginBottom: '14px' },
  warnBar:    { background: 'var(--color-warning-soft)', border: '1px solid var(--color-warning)', color: 'var(--color-warning-strong)', borderRadius: '12px', padding: '11px 14px', marginBottom: '14px' },
  warnLink:   { color: 'inherit', fontWeight: 700, textDecoration: 'underline' },
  fieldsetLimpio: { border: 0, margin: 0, padding: 0, minWidth: 0 },
  errorBar:   { background: 'var(--color-danger-soft)', border: '1px solid var(--color-danger-soft)', color: 'var(--color-danger-strong)', borderRadius: '12px', padding: '11px 14px', marginBottom: '14px' },
  cardGrid:   { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(min(320px, 100%), 1fr))', gap: '16px' },
  urgentSection: { background: 'var(--color-danger-soft)', border: '2px solid var(--color-danger)', borderRadius: '12px', padding: '14px', marginBottom: '18px' },
  urgentTitle: { color: 'var(--color-danger)', margin: '0 0 12px', fontSize: '16px' },
  urgentItem: { display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'center', gap: '14px', padding: '12px', background: 'var(--color-surface)', borderRadius: '8px', marginTop: '8px', color: 'var(--color-danger-strong)' },
  btnUrgent: { background: 'var(--color-danger)', color: 'var(--color-on-primary)', border: 'none', borderRadius: '8px', padding: '9px 14px', cursor: 'pointer', fontWeight: '700', whiteSpace: 'nowrap' },
  btnSmall: { background: 'var(--color-primary)', color: 'var(--color-on-primary)', border: 'none', borderRadius: '7px', padding: '8px 16px', cursor: 'pointer', fontSize: '12px', fontWeight: '700' },
  btnSmallDanger: { background: 'var(--color-danger)', color: 'var(--color-on-primary)' },
  btnSmallDisabled: { background: 'var(--color-surface-muted)', color: 'var(--color-text-muted)', border: '1px solid var(--color-border)', borderRadius: '7px', padding: '6px 9px', cursor: 'not-allowed', fontSize: '12px', fontWeight: '700' },
  overlay: { position: 'fixed', inset: 0, zIndex: 'var(--z-modal)', background: 'rgba(15, 42, 48, 0.5)', display: 'grid', placeItems: 'center', padding: '1rem' },
  modal: { width: 'min(34rem, 100%)', background: 'var(--color-surface)', borderRadius: 'var(--radius-lg)', padding: 'var(--spacing-6)', boxShadow: 'var(--shadow-lg)', display: 'grid', gap: 'var(--spacing-4)' },
  modalTitle: { margin: 0, color: 'var(--color-text-primary)', fontSize: '1.15rem', lineHeight: 1.3 },
  modalText: { margin: 0, color: 'var(--color-text-secondary)', fontSize: '0.9rem', lineHeight: 1.5 },
  modalActions: { display: 'flex', justifyContent: 'flex-end', flexWrap: 'wrap', gap: '0.6rem', marginTop: 'var(--spacing-2)' },
  btnCancel: { background: 'var(--color-surface-muted)', color: 'var(--color-text-primary)', border: 'none', borderRadius: '8px', padding: '10px 15px', cursor: 'pointer', fontWeight: '700' },
  btnDanger: { background: 'var(--color-danger)', color: 'var(--color-on-primary)', border: 'none', borderRadius: '8px', padding: '10px 15px', cursor: 'pointer', fontWeight: '700' },
};

// ─── Estilos tarjeta de incidente ─────────────────────────────────────────────

const SC = {
  card:       { background: 'var(--color-surface-alt)', border: '1.5px solid var(--color-border)', borderRadius: '14px', padding: '18px', display: 'flex', flexDirection: 'column', gap: '12px' },
  cardHeader: { display: 'flex', justifyContent: 'space-between', alignItems: 'center' },
  cardBody:   { display: 'flex', flexDirection: 'column', gap: '2px' },
  cardActions:{ display: 'flex', gap: '8px', flexWrap: 'wrap', paddingTop: '10px', borderTop: '1px solid var(--color-primary-soft)' },
  badge:      { display: 'inline-flex', alignItems: 'center', padding: '3px 10px', borderRadius: 'var(--radius-pill)', fontSize: 'var(--font-size-xs)', fontWeight: 700, whiteSpace: 'nowrap', lineHeight: 1.3 },
  idTag:      { background: 'var(--color-primary-soft)', color: 'var(--color-primary)', padding: '3px 10px', borderRadius: '8px', fontSize: '12px', fontWeight: '700' },
  btn:        { border: 'none', borderRadius: '8px', padding: '8px 16px', cursor: 'pointer', fontSize: '13px', fontWeight: '600' },
};