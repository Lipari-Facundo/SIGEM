import { useCallback, useEffect, useState } from 'react';
import Sidebar from '../components/Sidebar';
import { movilService, guardiaService } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { desfasajeMinutos, formatearFechaHora, formatearHora, parseFechaServidor } from '../utils/fechas';
import useConfirm from '../hooks/useConfirm';
import EncabezadoSeccion from '../components/ui/EncabezadoSeccion';
import useEnVivo from '../hooks/useEnVivo';
import { compararPorBaseMovil, etiquetaBaseMovil } from '../utils/moviles';

const estadoLabel = { ACTIVA: 'Activa', FINALIZADA: 'Finalizada' };
const DESFASAJE_MAXIMO_MIN = 5;
const HORAS_AVISO_CIERRE = 12;
const DURACION_AVISO_CIERRE_MS = 8000;
const CLAVE_AVISOS_CIERRE = 'sigem.avisosCierreGuardia';
const leerAvisosVistos = () => {
  try { return JSON.parse(localStorage.getItem(CLAVE_AVISOS_CIERRE) || '[]'); } catch { return []; }
};
const marcarAvisoVisto = (id) => {
  const vistos = [...leerAvisosVistos().filter((v) => v !== id), id].slice(-20);
  try { localStorage.setItem(CLAVE_AVISOS_CIERRE, JSON.stringify(vistos)); } catch { /* sin almacenamiento */ }
  return vistos;
};

export default function Guardias() {
  const confirmar = useConfirm();
  const { user } = useAuth();
  const [moviles, setMoviles]   = useState([]);
  const [guardias, setGuardias] = useState([]);
  const [turnos, setTurnos]     = useState([]);
  const [desfasaje, setDesfasaje] = useState(0);
  const [movilId, setMovilId]   = useState('');
  const [turno, setTurno]       = useState('');
  const [loading, setLoading]   = useState(false);
  const [msg, setMsg]           = useState('');
  const [error, setError]       = useState('');

  const esCoordinador = user?.rol === 'JEF';
  const esDespachador = user?.rol === 'DES';
  // Coordinación y Despacho hacen guardia en la central, sin móvil
  const enCentral = esCoordinador || esDespachador;
  const guardiaActiva = guardias.find(g => g.estado === 'ACTIVA') || null;
  const ultimaCerradaSola = !guardiaActiva && guardias.find(g =>
    g.estado === 'FINALIZADA' && g.cierreAutomatico
    && Date.now() - (parseFechaServidor(g.fechaFin)?.getTime() ?? 0) < HORAS_AVISO_CIERRE * 3600000);

  // El aviso de cierre automático se muestra unos segundos y una sola vez por guardia (no vuelve al navegar)
  const idCierre = ultimaCerradaSola ? ultimaCerradaSola.id : null;
  const [avisosVistos, setAvisosVistos] = useState(() => leerAvisosVistos());
  const mostrarAvisoCierre = idCierre != null && !avisosVistos.includes(idCierre);
  useEffect(() => {
    if (!mostrarAvisoCierre) return undefined;
    const temporizador = setTimeout(() => setAvisosVistos(marcarAvisoVisto(idCierre)), DURACION_AVISO_CIERRE_MS);
    return () => clearTimeout(temporizador);
  }, [mostrarAvisoCierre, idCierre]);

  const cargarDatos = useCallback(async () => {
    try {
      const [guardiasRes, turnosRes, movilesRes] = await Promise.all([
        guardiaService.listar(),
        guardiaService.turnos(),
        enCentral ? Promise.resolve({ data: [] }) : movilService.listarOperativos(),
      ]);
      setGuardias(Array.isArray(guardiasRes.data) ? guardiasRes.data : []);
      setMoviles(Array.isArray(movilesRes.data) ? [...movilesRes.data].sort(compararPorBaseMovil) : []);
      const lista = Array.isArray(turnosRes.data?.turnos) ? turnosRes.data.turnos : [];
      setTurnos(lista);
      setDesfasaje(desfasajeMinutos(turnosRes.data?.ahora));
      setTurno(actual => (lista.some(t => t.codigo === actual && t.disponible)
        ? actual
        : (lista.find(t => t.disponible)?.codigo || '')));
    } catch {
      setError('No se pudieron cargar los datos. Volvé a intentarlo.');
    }
  }, [enCentral]);
  // Tiempo real: recarga cuando otro rol cambia estos datos, sin refrescar la página.
  useEnVivo(['guardias', 'incidentes', 'moviles'], () => { cargarDatos(); });

  useEffect(() => { cargarDatos(); }, [cargarDatos]);

  // Con una guardia activa se refresca cada minuto: así se ve el cierre automático al terminar el turno.
  useEffect(() => {
    if (!guardiaActiva) return undefined;
    const id = setInterval(cargarDatos, 60000);
    return () => clearInterval(id);
  }, [guardiaActiva, cargarDatos]);

  const mostrarMsg   = (t) => { setMsg(t);   setTimeout(() => setMsg(''),   3500); };
  const mostrarError = (t) => { setError(t); setTimeout(() => setError(''), 6000); };

  const iniciarGuardia = async () => {
    if (guardiaActiva) { mostrarError('Ya tenés una guardia activa. Finalizala antes de iniciar otra.'); return; }
    if (!enCentral && !movilId) { mostrarError('Seleccioná una base operativa para iniciar la guardia.'); return; }
    if (!turno) { mostrarError('No hay ningún turno disponible para iniciar en este horario.'); return; }
    setLoading(true);
    try {
      await guardiaService.iniciar(enCentral ? { turno } : { movilId: Number(movilId), turno });
      mostrarMsg('Guardia iniciada correctamente');
      window.dispatchEvent(new Event('sigem:guardia-actualizada'));
      setMovilId('');
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'Error al iniciar la guardia');
      await cargarDatos();
    } finally { setLoading(false); }
  };

  const finalizarGuardia = async (id) => {
    if (!(await confirmar({ titulo: 'Finalizar guardia', mensaje: 'Ya no vas a poder recibir incidentes en este turno.', textoConfirmar: 'Finalizar guardia', tono: 'danger' }))) return;
    setLoading(true);
    try {
      await guardiaService.finalizar(id);
      mostrarMsg('Guardia finalizada correctamente');
      window.dispatchEvent(new Event('sigem:guardia-actualizada'));
      await cargarDatos();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'Error al finalizar la guardia');
    } finally { setLoading(false); }
  };

  const sinTurnosDisponibles = turnos.length > 0 && !turnos.some(t => t.disponible);
  const iniciarDeshabilitado = loading || !!guardiaActiva || !turno
    || (!enCentral && moviles.length === 0);

  return (
    <div style={S.page}>
      <Sidebar />
      <main style={S.main}>

        <EncabezadoSeccion
          antetitulo="Turnos"
          titulo="Guardia"
          descripcion={esCoordinador ? 'Registrá tu turno de coordinación desde la central de operaciones.'
            : esDespachador ? 'Iniciá tu guardia de despacho para registrar y gestionar incidentes.'
            : 'Iniciá y finalizá tu turno desde aquí.'}
        />

        {msg   && <div style={S.msgBar}>{msg}</div>}
        {error && <div style={S.errorBar} role="alert">{error}</div>}

        {Math.abs(desfasaje) > DESFASAJE_MAXIMO_MIN && (
          <div style={S.warnBar} role="alert">
            El reloj de esta computadora está {Math.abs(desfasaje)} minutos {desfasaje > 0 ? 'adelantado' : 'atrasado'} respecto
            del servidor. Los horarios de guardia se toman con la hora del servidor (Argentina); revisá la hora del equipo.
          </div>
        )}

        {guardiaActiva?.turnoExcedido && (
          <div style={S.warnBar} role="alert">
            ⏰ Tu turno {guardiaActiva.turno} terminó a las {formatearHora(guardiaActiva.fechaFinProgramada)}, pero tenés
            incidentes activos. La guardia sigue abierta y se cerrará sola cuando los finalices.
          </div>
        )}

        {mostrarAvisoCierre && (
          <div style={S.infoBar} role="status">
            ℹ️ Tu guardia del turno {ultimaCerradaSola.turno} se cerró automáticamente a las {formatearHora(ultimaCerradaSola.fechaFin)} porque terminó el turno.
          </div>
        )}

        {/* ── Iniciar guardia ── */}
        <section style={S.card}>
          <h2 style={S.sectionTitle}>Iniciar guardia</h2>

          {guardiaActiva ? (
            <p style={S.activaInfo}>
              Ya tenés una guardia activa (turno {guardiaActiva.turno}, iniciada {formatearFechaHora(guardiaActiva.fechaInicio)}
              {guardiaActiva.fechaFinProgramada ? `, termina ${formatearFechaHora(guardiaActiva.fechaFinProgramada)}` : ''}).
              Finalizala para poder iniciar otra.
            </p>
          ) : (
          <div style={enCentral ? S.gridCentral : S.grid2}>

            {!enCentral && <div style={S.field}>
              <label style={S.label} htmlFor="guardia-movil">Base operativa</label>
              <select
                id="guardia-movil"
                style={S.input}
                value={movilId}
                onChange={e => setMovilId(e.target.value)}
              >
                <option value="">Seleccioná una base operativa</option>
                {moviles.map(m => (
                  <option key={m.id} value={m.id}>
                    {etiquetaBaseMovil(m)}
                  </option>
                ))}
              </select>
              {moviles.length === 0 && (
                <p style={S.hint}>No hay móviles operativos disponibles en este momento.</p>
              )}
            </div>}

            {enCentral && (
              <div style={S.centralLocation}>
                <span style={S.centralIcon} aria-hidden="true">🏢</span>
                <span style={S.centralTexto}>
                  <strong>{esDespachador ? 'Central de despacho' : 'Central de operaciones'}</strong>
                  <small style={S.centralDetalle}>
                    {esDespachador ? 'Guardia de despacho, sin móvil asignado' : 'Guardia administrativa, sin móvil asignado'}
                  </small>
                </span>
              </div>
            )}

            <div style={S.field}>
              <label style={S.label} htmlFor="guardia-turno">Turno</label>
              <select
                id="guardia-turno"
                style={S.input}
                value={turno}
                onChange={e => setTurno(e.target.value)}
              >
                {turno === '' && <option value="">Sin turnos disponibles ahora</option>}
                {turnos.map(t => (
                  <option key={t.codigo} value={t.codigo} disabled={!t.disponible}>
                    {t.etiqueta}{t.disponible ? '' : ` — desde las ${formatearHora(t.disponibleDesde)}`}
                  </option>
                ))}
              </select>
              <p style={S.hintNeutral}>
                Podés iniciar un turno hasta 1 hora antes de su horario. Hora del servidor (Argentina).
              </p>
              {sinTurnosDisponibles && <p style={S.hint}>Ningún turno puede iniciarse en este horario.</p>}
            </div>

          </div>
          )}
          <button
            style={{ ...S.btnPrimary, ...(iniciarDeshabilitado ? S.btnDisabled : {}) }}
            onClick={iniciarGuardia}
            disabled={iniciarDeshabilitado}
            title={guardiaActiva ? 'Ya tenés una guardia activa' : undefined}
          >
            {loading ? 'Procesando...' : 'Iniciar guardia'}
          </button>
        </section>

        {/* ── Guardias recientes ── */}
        <section style={S.card}>
          <h2 style={S.sectionTitle}>Guardias recientes</h2>
          <div style={{ overflowX: 'auto' }}>
            <table style={S.table} className="tabla-apilable">
              <thead>
                <tr>
                  {['#','Destino de guardia','Móvil','Turno','Inicio','Fin programado','Fin','Estado','Acción'].map(h => (
                    <th key={h} style={S.th}>{h}</th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {guardias.length === 0 ? (
                  <tr>
                    <td colSpan={9} style={S.empty}>
                      No hay guardias registradas. Iniciá una guardia para comenzar.
                    </td>
                  </tr>
                ) : (
                  guardias.map(g => (
                    <tr key={g.id}>
                      <td style={S.td}>{g.id}</td>
                      <td style={{ ...S.td, fontWeight: '600' }}>
                        {g.tipoGuardia === 'CENTRAL' ? 'Central de operaciones' : g.tipoGuardia === 'DESPACHO' ? 'Central de despacho' : etiquetaBaseMovil(g.movil)}
                      </td>
                      <td style={S.td}>
                        {g.movil ? `${g.movil.patente} / ${g.movil.marca} ${g.movil.modelo}` : g.tipoGuardia === 'CENTRAL' || g.tipoGuardia === 'DESPACHO' ? 'Sin móvil' : '—'}
                      </td>
                      <td style={S.td}>{g.turno}</td>
                      <td style={S.td}>
                        {formatearFechaHora(g.fechaInicio)}
                      </td>
                      <td style={S.td}>
                        {formatearFechaHora(g.fechaFinProgramada)}
                      </td>
                      <td style={S.td}>
                        {formatearFechaHora(g.fechaFin)}
                        {g.cierreAutomatico && <small style={S.autoTag}> (automático)</small>}
                      </td>
                      <td style={S.td}>
                        <span style={{
                          ...S.badge,
                          background: g.estado === 'ACTIVA' ? 'var(--color-success-soft)' : 'var(--color-page-bg)',
                          color:      g.estado === 'ACTIVA' ? 'var(--color-success)' : 'var(--color-text-muted)',
                        }}>
                          {estadoLabel[g.estado] || g.estado}
                        </span>
                        {g.estado === 'ACTIVA' && g.turnoExcedido && <small style={S.autoTag}> turno excedido</small>}
                      </td>
                      <td style={S.td}>
                        {g.estado === 'ACTIVA' ? (
                          <button
                            style={S.btnSecondary}
                            onClick={() => finalizarGuardia(g.id)}
                            disabled={loading}
                          >
                            Finalizar
                          </button>
                        ) : (
                          <span style={{ color: 'var(--color-text-muted)', fontSize: '12px' }}>Sin acción</span>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </section>

      </main>
    </div>
  );
}

const S = {
  page:        { display: 'flex', minHeight: '100vh', },
  main:        { flex: 1, background: 'var(--color-surface-hover)', padding: '20px' },
  header:      { marginBottom: '16px' },
  h1:          { fontSize: '28px', margin: 0, color: 'var(--color-primary-strong)', fontWeight: '700' },
  sub:         { color: 'var(--color-text-muted)', marginTop: '4px', fontSize: '13px' },
  card:        { background: 'var(--color-surface)', borderRadius: '16px', padding: '20px', marginBottom: '18px', boxShadow: '0 4px 14px rgba(0,0,0,0.05)' },
  sectionTitle:{ fontSize: '15px', fontWeight: '700', marginBottom: '16px', color: 'var(--color-primary-strong)' },
  grid2:       { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 16rem), 1fr))', gap: '16px', marginBottom: '16px' },
  gridCentral: { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(min(100%, 16rem), 1fr))', gap: '16px', marginBottom: '16px', alignItems: 'stretch' },
  centralLocation: { display: 'flex', alignItems: 'center', gap: '12px', minHeight: '48px', padding: '12px', background: 'var(--color-primary-soft)', border: '1px solid var(--color-border)', borderRadius: '10px', color: 'var(--color-text-primary)' },
  centralIcon: { fontSize: '1.4rem' },
  centralTexto: { display: 'grid', gap: '2px', minWidth: 0 },
  centralDetalle: { color: 'var(--color-text-secondary)', fontSize: 'var(--font-size-sm)' },
  field:       { display: 'flex', flexDirection: 'column', gap: '6px' },
  label:       { fontSize: '13px', fontWeight: '600', color: 'var(--color-primary-strong)' },
  hint:        { fontSize: '12px', color: 'var(--color-danger)', margin: '4px 0 0' },
  hintNeutral: { fontSize: '12px', color: 'var(--color-text-muted)', margin: '4px 0 0' },
  activaInfo:  { fontSize: '13px', color: 'var(--color-text-primary)', background: 'var(--color-success-soft)', border: '1px solid var(--color-success-soft)', borderRadius: '10px', padding: '12px', margin: '0 0 16px' },
  btnDisabled: { opacity: 0.55, cursor: 'not-allowed' },
  autoTag:     { color: 'var(--color-warning)', fontSize: 'var(--font-size-xxs)', fontWeight: '600' },
  warnBar:     { background: 'var(--color-warning-soft)', border: '1px solid var(--color-warning-soft)', color: 'var(--color-warning)', borderRadius: '12px', padding: '12px 16px', marginBottom: '16px' },
  infoBar:     { background: 'var(--color-info-soft)', border: '1px solid var(--color-border-strong)', color: 'var(--color-info-strong)', borderRadius: '12px', padding: '12px 16px', marginBottom: '16px' },
  input:       { width: '100%', border: '1.5px solid var(--color-border)', borderRadius: '10px', padding: '10px 12px', fontSize: '13px', color: 'var(--color-text-primary)', outline: 'none', background: 'var(--color-surface)', boxSizing: 'border-box' },
  btnPrimary:  { background: 'var(--color-primary-strong)', color: 'var(--color-on-primary)', border: 'none', borderRadius: '10px', padding: '10px 20px', cursor: 'pointer', fontWeight: '700', fontSize: '13px' },
  btnSecondary:{ background: 'var(--color-surface-hover)', color: 'var(--color-primary-strong)', border: '1px solid var(--color-border)', borderRadius: '10px', padding: '7px 12px', cursor: 'pointer', fontSize: '12px' },
  table:       { width: '100%', borderCollapse: 'collapse', tableLayout: 'fixed' },
  th:          { textAlign: 'left', padding: '11px 12px', borderBottom: '2px solid var(--color-page-bg)', color: 'var(--color-primary-strong)', fontSize: '13px', fontWeight: '700', whiteSpace: 'normal' },
  td:          { padding: '11px 12px', borderBottom: '1px solid var(--color-page-bg)', color: 'var(--color-primary-strong)', fontSize: '13px', verticalAlign: 'middle', whiteSpace: 'normal', wordBreak: 'break-word' },
  empty:       { padding: '28px', color: 'var(--color-text-muted)', textAlign: 'center' },
  badge:       { display: 'inline-flex', padding: '4px 10px', borderRadius: '20px', fontSize: '12px', fontWeight: '600' },
  msgBar:      { background: 'var(--color-success-soft)', border: '1px solid var(--color-success-soft)', color: 'var(--color-success-strong)', borderRadius: '12px', padding: '12px 16px', marginBottom: '16px' },
  errorBar:    { background: 'var(--color-danger-soft)', border: '1px solid var(--color-danger-soft)', color: 'var(--color-danger-strong)', borderRadius: '12px', padding: '12px 16px', marginBottom: '16px' },
};