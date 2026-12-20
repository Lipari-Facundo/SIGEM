import { useState, useEffect } from 'react';
import { movilService } from '../services/api';
import Sidebar from '../components/Sidebar';
import { reglas, validar, hayErrores, hoyIso, MENSAJE_REVISAR } from '../utils/validaciones';
import Modal from '../components/ui/Modal';
import EncabezadoSeccion from '../components/ui/EncabezadoSeccion';
import Button from '../components/ui/Button';
import Tabs from '../components/ui/Tabs';
import { comoLista } from '../utils/listas';
import { formatearFechaHora } from '../utils/fechas';
import useEnVivo from '../hooks/useEnVivo';

// ─── Constantes de dominio ────────────────────────────────────────────────────

const TIPOS_MOVIL = [
  { value: 'AMBULANCIA_UTIM',     label: 'Ambulancia UTIM' },
  { value: 'AMBULANCIA_TRASLADO', label: 'Ambulancia Traslado' },
  { value: 'VEHICULO_APOYO',      label: 'Vehículo de Apoyo' },
  { value: 'OTRO',                label: 'Otro' },
];

const ESTADOS_MOVIL = [
  { value: 'OPERATIVO',          label: 'Operativo' },
  { value: 'EN_SERVICIO',        label: 'En servicio' },
  { value: 'EN_TRASLADO',        label: 'En traslado' },
  { value: 'EN_MANTENIMIENTO',   label: 'En mantenimiento' },
  { value: 'FUERA_DE_SERVICIO',  label: 'Fuera de servicio' },
];

const estadoColor = (estado) => ({
  OPERATIVO:         { bg: 'var(--color-success-soft)', color: 'var(--color-success)' },
  EN_SERVICIO:       { bg: 'var(--color-info-soft)', color: 'var(--color-info)' },
  EN_TRASLADO:       { bg: 'var(--color-warning-soft)', color: 'var(--color-warning-strong)' },
  EN_MANTENIMIENTO:  { bg: 'var(--color-warning-soft)', color: 'var(--color-danger)' },
  FUERA_DE_SERVICIO: { bg: 'var(--color-danger-soft)', color: 'var(--color-danger)' },
}[estado] || { bg: 'var(--color-page-bg)', color: 'var(--color-text-primary)' });

const tipoLabel = (tipo) =>
  TIPOS_MOVIL.find(t => t.value === tipo)?.label || tipo;

const estadoLabel = (estado) =>
  ESTADOS_MOVIL.find(e => e.value === estado)?.label || estado;

// ─── Formulario vacío ─────────────────────────────────────────────────────────

const ANIO_MAXIMO = new Date().getFullYear() + 1;

const ESQUEMA_MOVIL = {
  tipoMovil:          [reglas.requerido('Elegí el tipo de móvil.')],
  marca:              [reglas.requerido('La marca es obligatoria.'), reglas.conLetras, reglas.largoMaximo(100)],
  modelo:             [reglas.requerido('El modelo es obligatorio.'), reglas.largoMaximo(100)],
  patente:            [reglas.requerido('La patente es obligatoria.'), reglas.patente],
  anio:               [reglas.requerido('El año es obligatorio.'), reglas.entero({ min: 1980, max: ANIO_MAXIMO, mensaje: `Ingresá un año entre 1980 y ${ANIO_MAXIMO}.` })],
  numeroInterno:      [reglas.requerido('El número interno es obligatorio.'), reglas.largoMaximo(20)],
  fechaRegistro:      [reglas.requerido('La fecha de registro es obligatoria.'), reglas.fechaNoFutura],
  baseOperativa:      [reglas.requerido('La base operativa es obligatoria.'), reglas.conLetras, reglas.largoMaximo(255)],
  kilometrajeActual:  [reglas.entero({ min: 0, max: 2000000, mensaje: 'Kilometraje entre 0 y 2.000.000.' })],
  capacidadPacientes: [reglas.entero({ min: 0, max: 10, mensaje: 'Capacidad entre 0 y 10 pacientes.' })],
  observaciones:      [reglas.largoMaximo(500)],
};

const EMPTY_FORM = {
  tipoMovil: 'AMBULANCIA_UTIM',
  marca: '',
  modelo: '',
  patente: '',
  anio: '',
  numeroInterno: '',
  fechaRegistro: hoyIso(),
  baseOperativa: '',
  kilometrajeActual: '',
  capacidadPacientes: '',
  observaciones: '',
  estadoMovil: 'OPERATIVO',
};

// ─── Componente principal ─────────────────────────────────────────────────────

export default function Moviles() {
  const [lista, setLista]         = useState([]);
  const [filtro, setFiltro]       = useState('');
  const [modal, setModal]         = useState(null); // null | 'crear' | 'editar'
  const [form, setForm]           = useState(EMPTY_FORM);
  const [erroresCampo, setErroresCampo] = useState({});
  const [editId, setEditId]       = useState(null);
  const [loading, setLoading]     = useState(false);
  const [msg, setMsg]             = useState('');
  const [error, setError]         = useState('');
  const [pestana, setPestana]     = useState('activos'); // 'activos' | 'bajas'
  const [bajas, setBajas]         = useState([]);
  const [filtroBajas, setFiltroBajas] = useState('');
  const [movilBaja, setMovilBaja] = useState(null); // móvil a dar de baja (modal con motivo)
  const [motivoBaja, setMotivoBaja] = useState('');
  const [errorBaja, setErrorBaja] = useState('');
  const [guardandoBaja, setGuardandoBaja] = useState(false);

  useEffect(() => { cargar(); }, []);

  // ─── Carga de datos ─────────────────────────────────────────

  const cargar = async () => {
    try {
      const [res, resBajas] = await Promise.all([movilService.listar(), movilService.listarBajas()]);
      setLista(comoLista(res.data));
      setBajas(comoLista(resBajas.data));
    } catch {
      mostrarError('Error al cargar la lista de móviles');
    }
  };
  // Tiempo real: recarga cuando otro rol cambia estos datos, sin refrescar la página.
  useEnVivo(['moviles', 'guardias'], () => { cargar(); });

  // ─── Helpers de mensajes ────────────────────────────────────

  const mostrarMsg = (t) => { setMsg(t); setTimeout(() => setMsg(''), 3500); };
  const mostrarError = (t) => { setError(t); setTimeout(() => setError(''), 4000); };

  // ─── Filtro local ───────────────────────────────────────────

  const listaFiltrada = lista.filter(m =>
    [m.numeroInterno, m.patente, m.marca, m.modelo, m.baseOperativa]
      .some(v => v?.toLowerCase().includes(filtro.toLowerCase()))
  );

  const bajasFiltradas = bajas.filter(m =>
    [m.numeroInterno, m.patente, m.marca, m.modelo, m.motivoBaja]
      .some(v => v?.toLowerCase().includes(filtroBajas.toLowerCase()))
  );

  // Recuento de la flota: activos por estado + dados de baja
  const recuento = {
    total: lista.length + bajas.length,
    activos: lista.length,
    operativos: lista.filter(m => m.estadoMovil === 'OPERATIVO').length,
    noDisponibles: lista.filter(m => m.estadoMovil !== 'OPERATIVO').length,
    bajas: bajas.length,
  };

  // ─── Abrir modales ──────────────────────────────────────────

  const abrirCrear = () => {
    setError('');
    setErroresCampo({});
    setForm(EMPTY_FORM);
    setModal('crear');
  };

  const abrirEditar = (m) => {
    setError('');
    setErroresCampo({});
    setForm({
      tipoMovil:          m.tipoMovil,
      marca:              m.marca,
      modelo:             m.modelo,
      patente:            m.patente,
      anio:               m.anio,
      numeroInterno:      m.numeroInterno,
      fechaRegistro:      m.fechaRegistro,
      baseOperativa:      m.baseOperativa,
      kilometrajeActual:  m.kilometrajeActual ?? '',
      capacidadPacientes: m.capacidadPacientes ?? '',
      observaciones:      m.observaciones ?? '',
      estadoMovil:        m.estadoMovil,
    });
    setEditId(m.id);
    setModal('editar');
  };

  // ─── Guardar (crear o editar) ───────────────────────────────

  const guardar = async () => {
    setError('');

    const errores = validar(form, ESQUEMA_MOVIL);
    setErroresCampo(errores);
    if (hayErrores(errores)) { setError(MENSAJE_REVISAR); return; }

    setLoading(true);
    try {
      const payload = {
        ...form,
        patente:            form.patente.toUpperCase().replace(/[\s-]/g, ''),
        numeroInterno:      form.numeroInterno.toUpperCase().trim(),
        anio:               Number(form.anio),
        kilometrajeActual:  form.kilometrajeActual !== '' ? Number(form.kilometrajeActual) : null,
        capacidadPacientes: form.capacidadPacientes !== '' ? Number(form.capacidadPacientes) : null,
      };

      if (modal === 'crear') {
        await movilService.registrar(payload);
        mostrarMsg('Móvil registrado correctamente');
      } else {
        await movilService.modificar(editId, payload);
        mostrarMsg('Móvil modificado correctamente');
      }
      setModal(null);
      setEditId(null);
      setForm(EMPTY_FORM);
      await cargar();
    } catch (e) {
      if (e.response?.status === 403) {
        setError('No tienes permisos para guardar este móvil.');
      } else {
        setError(e.response?.data?.message || 'Error al guardar el móvil');
      }
    } finally {
      setLoading(false);
    }
  };

  // ─── Dar de baja (baja lógica con motivo) ───────────────────

  const abrirBaja = (m) => {
    setMovilBaja(m);
    setMotivoBaja('');
    setErrorBaja('');
  };

  const cerrarBaja = () => {
    if (guardandoBaja) return;
    setMovilBaja(null);
    setErrorBaja('');
  };

  const darDeBaja = async () => {
    if (!motivoBaja.trim()) {
      setErrorBaja('Indicá el motivo de la baja.');
      return;
    }
    setGuardandoBaja(true);
    try {
      await movilService.darDeBaja(movilBaja.id, motivoBaja.trim());
      mostrarMsg(`Móvil ${movilBaja.numeroInterno} dado de baja`);
      setMovilBaja(null);
      cargar();
    } catch (e) {
      // El modal queda abierto para que se vea el motivo del rechazo (p. ej. equipos asignados)
      setErrorBaja(e.response?.data?.message || 'No se pudo dar de baja el móvil.');
    } finally {
      setGuardandoBaja(false);
    }
  };

  // ─── Render ─────────────────────────────────────────────────

  return (
    <div style={S.page}>
      <Sidebar />

      <main style={S.main}>
        {/* Header */}
        <EncabezadoSeccion
          antetitulo="Flota"
          titulo="Gestión de móviles"
          descripcion={`${lista.length} móvil${lista.length !== 1 ? 'es' : ''} activo${lista.length !== 1 ? 's' : ''}${bajas.length ? ` · ${bajas.length} dado${bajas.length !== 1 ? 's' : ''} de baja` : ''}`}
          acciones={<Button onClick={abrirCrear}>Nuevo móvil</Button>}
        />

        <Tabs
          ariaLabel="Secciones de la flota"
          items={[
            { id: 'activos', label: 'Flota activa', badge: lista.length },
            { id: 'bajas', label: 'Dados de baja', badge: bajas.length },
          ]}
          value={pestana}
          onChange={setPestana}
        />

        {/* Mensajes */}
        {msg   && <div style={S.msgBar}>{msg}</div>}
        {error && <div style={S.errorBar}>{error}</div>}

        {pestana === 'bajas' && (
          <>
            {/* Recuento de la flota */}
            <div style={S.recuento}>
              {[
                { etiqueta: 'Flota registrada', valor: recuento.total, detalle: 'activos + dados de baja' },
                { etiqueta: 'Activos', valor: recuento.activos, detalle: `${recuento.operativos} operativos · ${recuento.noDisponibles} no disponibles` },
                { etiqueta: 'Dados de baja', valor: recuento.bajas, detalle: recuento.total ? `${Math.round((recuento.bajas / recuento.total) * 100)}% de la flota registrada` : '—' },
              ].map(item => (
                <div key={item.etiqueta} style={S.recuentoItem}>
                  <span style={S.recuentoEtiqueta}>{item.etiqueta}</span>
                  <strong style={S.recuentoValor}>{item.valor}</strong>
                  <small style={S.recuentoDetalle}>{item.detalle}</small>
                </div>
              ))}
            </div>

            <div style={S.searchBar}>
              <input
                style={S.searchInput}
                placeholder="Buscar por número interno, patente, marca, modelo o motivo..."
                value={filtroBajas}
                onChange={e => setFiltroBajas(e.target.value)}
              />
            </div>

            <div style={S.tableCard}>
              <table style={S.table} className="tabla-apilable">
                <thead>
                  <tr style={S.tableHead}>
                    {['N° Interno','Patente','Tipo','Marca / Modelo','Base Operativa','Fecha de baja','Motivo'].map(h => (
                      <th key={h} style={S.th}>{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {bajasFiltradas.length === 0 && (
                    <tr>
                      <td colSpan={7} style={S.empty}>
                        {filtroBajas ? 'No se encontraron bajas para la búsqueda.' : 'Todavía no se dio de baja ningún móvil.'}
                      </td>
                    </tr>
                  )}
                  {bajasFiltradas.map(m => (
                    <tr key={m.id} style={S.tr}>
                      <td style={S.td}><code style={S.code}>{m.numeroInterno}</code></td>
                      <td style={S.td}><code style={S.code}>{m.patente}</code></td>
                      <td style={S.td}>{tipoLabel(m.tipoMovil)}</td>
                      <td style={{ ...S.td, fontWeight: '600' }}>{m.marca} {m.modelo}</td>
                      <td style={S.td}>{m.baseOperativa}</td>
                      <td style={S.td}>{formatearFechaHora(m.fechaBaja)}</td>
                      <td style={{ ...S.td, whiteSpace: 'pre-wrap', maxWidth: '360px' }}>{m.motivoBaja}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </>
        )}

        {pestana === 'activos' && (<>
        {/* Búsqueda */}
        <div style={S.searchBar}>
          <input
            style={S.searchInput}
            placeholder="Buscar por número interno, patente, marca, modelo o base..."
            value={filtro}
            onChange={e => setFiltro(e.target.value)}
          />
        </div>

        {/* Tabla */}
        <div style={S.tableCard}>
          <table style={S.table} className="tabla-apilable">
            <thead>
              <tr style={S.tableHead}>
                {['ID','Tipo','Marca / Modelo','Patente','Año','N° Interno','Base Operativa','Estado','Fecha Registro','Acciones'].map(h => (
                  <th key={h} style={S.th}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {listaFiltrada.length === 0 && (
                <tr>
                  <td colSpan={10} style={S.empty}>
                    {filtro ? 'No se encontraron resultados para la búsqueda.' : 'No hay móviles registrados. Hacé clic en "Nuevo móvil".'}
                  </td>
                </tr>
              )}
              {listaFiltrada.map(m => {
                const ec = estadoColor(m.estadoMovil);
                return (
                  <tr key={m.id} style={S.tr}>
                    <td style={S.td}><span style={S.idBadge}>#{m.id}</span></td>
                    <td style={S.td}>{tipoLabel(m.tipoMovil)}</td>
                    <td style={{ ...S.td, fontWeight: '600' }}>{m.marca} {m.modelo}</td>
                    <td style={S.td}><code style={S.code}>{m.patente}</code></td>
                    <td style={S.td}>{m.anio}</td>
                    <td style={S.td}><code style={S.code}>{m.numeroInterno}</code></td>
                    <td style={S.td}>{m.baseOperativa}</td>
                    <td style={S.td}>
                      <span style={{ ...S.badge, background: ec.bg, color: ec.color }}>
                        {estadoLabel(m.estadoMovil)}
                      </span>
                    </td>
                    <td style={S.td}>{m.fechaRegistro}</td>
                    <td style={S.td}>
                      <div style={S.actions}>
                        <button onClick={() => abrirEditar(m)} style={S.btnEdit}>Editar</button>
                        <button onClick={() => abrirBaja(m)} style={S.btnDanger}>Dar de baja</button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
        </>)}
      </main>

      {/* ── Modal Crear / Editar ───────────────────────────── */}
      {modal && (
        <Modal open sinMarco onClose={() => setModal(null)} panelStyle={S.modal} etiqueta="Formulario de móvil">
            <h3 style={S.modalTitle}>
              {modal === 'crear' ? 'Registrar Nuevo Móvil' : 'Modificar Móvil'}
            </h3>

            {error && <div style={{ ...S.errorBar, marginBottom: '16px' }}>{error}</div>}

            {/* Sección: Datos generales */}
            <p style={S.sectionLabel}>Datos generales</p>
            <div style={S.grid2}>
              <Field label="Tipo de móvil *">
                <select style={S.input} value={form.tipoMovil} onChange={e => setForm({ ...form, tipoMovil: e.target.value })}>
                  {TIPOS_MOVIL.map(t => <option key={t.value} value={t.value}>{t.label}</option>)}
                </select>
              </Field>
              <Field label="Marca *" error={erroresCampo.marca}>
                <input style={S.input} className={erroresCampo.marca ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.marca)} value={form.marca} onChange={e => setForm({ ...form, marca: e.target.value })} placeholder="Ej: Ford" />
              </Field>
              <Field label="Modelo *" error={erroresCampo.modelo}>
                <input style={S.input} className={erroresCampo.modelo ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.modelo)} value={form.modelo} onChange={e => setForm({ ...form, modelo: e.target.value })} placeholder="Ej: Transit" />
              </Field>
              <Field label="Patente *" error={erroresCampo.patente}>
                <input style={S.input} className={erroresCampo.patente ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.patente)} value={form.patente} onChange={e => setForm({ ...form, patente: e.target.value.toUpperCase() })} placeholder="Ej: AB123CD o ABC123" maxLength={9} />
              </Field>
              <Field label="Año *" error={erroresCampo.anio}>
                <input style={S.input} className={erroresCampo.anio ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.anio)} type="number" value={form.anio} onChange={e => setForm({ ...form, anio: e.target.value })} placeholder="Ej: 2022" min={1980} max={ANIO_MAXIMO} />
              </Field>
              <Field label="Número interno *" error={erroresCampo.numeroInterno}>
                <input style={S.input} className={erroresCampo.numeroInterno ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.numeroInterno)} value={form.numeroInterno} onChange={e => setForm({ ...form, numeroInterno: e.target.value.toUpperCase() })} placeholder="Ej: AMB-001" />
              </Field>
              <Field label="Fecha de registro *" error={erroresCampo.fechaRegistro}>
                <input style={S.input} className={erroresCampo.fechaRegistro ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.fechaRegistro)} type="date" max={hoyIso()} value={form.fechaRegistro} onChange={e => setForm({ ...form, fechaRegistro: e.target.value })} />
              </Field>
              <Field label="Base operativa *" error={erroresCampo.baseOperativa}>
                <input style={S.input} className={erroresCampo.baseOperativa ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.baseOperativa)} value={form.baseOperativa} onChange={e => setForm({ ...form, baseOperativa: e.target.value })} placeholder="Ej: Base Central Norte" />
              </Field>
            </div>

            {/* Sección: Datos operativos */}
            <p style={S.sectionLabel}>Datos operativos</p>
            <div style={S.grid2}>
              <Field label="Kilometraje actual" error={erroresCampo.kilometrajeActual}>
                <input style={S.input} className={erroresCampo.kilometrajeActual ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.kilometrajeActual)} type="number" value={form.kilometrajeActual} onChange={e => setForm({ ...form, kilometrajeActual: e.target.value })} placeholder="Ej: 45000" min={0} />
              </Field>
              {/* "Capacidad de pacientes" queda oculto: el valor existente se conserva y se reenvía al guardar */}
              <Field label="Estado *">
                <select style={S.input} value={form.estadoMovil} onChange={e => setForm({ ...form, estadoMovil: e.target.value })}>
                  {ESTADOS_MOVIL.map(e => <option key={e.value} value={e.value}>{e.label}</option>)}
                </select>
              </Field>
            </div>

            <Field label="Observaciones">
              <textarea
                style={{ ...S.input, resize: 'vertical', minHeight: '72px' }}
                value={form.observaciones}
                onChange={e => setForm({ ...form, observaciones: e.target.value })}
                placeholder="Observaciones adicionales sobre el vehículo..."
                maxLength={500}
              />
            </Field>

            {/* Acciones */}
            <div style={S.modalActions}>
              <button onClick={() => { setModal(null); setError(''); }} style={S.btnSecondary}>Cancelar</button>
              <button onClick={guardar} style={S.btnPrimary} disabled={loading}>
                {loading ? 'Guardando...' : 'Guardar'}
              </button>
            </div>
          </Modal>
      )}

      {/* ── Modal Dar de baja ───────────────────────────────── */}
      {movilBaja && (
        <Modal open sinMarco onClose={cerrarBaja} panelStyle={{ ...S.modal, maxWidth: '460px' }} etiqueta="Dar de baja el móvil">
            <h3 style={S.modalTitle}>Dar de baja {movilBaja.numeroInterno} · {movilBaja.patente}</h3>
            <p style={{ color: 'var(--color-text-muted)', fontSize: '14px', margin: '0 0 16px' }}>
              El móvil deja de estar disponible y sale del listado. Su historial (guardias, controles, incidentes
              y equipos) se conserva. Esta acción no se puede deshacer desde la aplicación.
            </p>
            {errorBaja && <div style={{ ...S.errorBar, marginBottom: '16px' }} role="alert">{errorBaja}</div>}
            <Field label="Motivo de la baja *">
              <textarea
                style={{ ...S.input, resize: 'vertical', minHeight: '80px' }}
                className={errorBaja && !motivoBaja.trim() ? 'campo-invalido' : undefined}
                value={motivoBaja}
                onChange={e => setMotivoBaja(e.target.value)}
                placeholder="Ej: Siniestro total, venta, fin de vida útil..."
                maxLength={500}
                autoFocus
              />
            </Field>
            <div style={S.modalActions}>
              <button onClick={cerrarBaja} style={S.btnSecondary} disabled={guardandoBaja}>Cancelar</button>
              <button onClick={darDeBaja} style={{ ...S.btnPrimary, background: 'var(--color-danger)' }} disabled={guardandoBaja}>
                {guardandoBaja ? 'Dando de baja...' : 'Dar de baja'}
              </button>
            </div>
          </Modal>
      )}
    </div>
  );
}

// ─── Sub-componente Field ─────────────────────────────────────────────────────

function Field({ label, error, children }) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '5px' }}>
      <label style={{ fontSize: '13px', fontWeight: '600', color: 'var(--color-text-primary)' }}>{label}</label>
      {children}
      {error && <small className="campo-error" role="alert">{error}</small>}
    </div>
  );
}

// ─── Estilos ──────────────────────────────────────────────────────────────────

const S = {
  page:        { display: 'flex', minHeight: '100vh', },
  main:        { flex: 1, background: 'var(--color-surface-hover)', padding: '24px' },
  header:      { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '18px', gap: '14px', flexWrap: 'wrap' },
  h1:          { fontSize: '26px', fontWeight: '700', color: 'var(--color-text-primary)', margin: 0 },
  sub:         { color: 'var(--color-text-muted)', margin: '4px 0 0', fontSize: '13px' },
  searchBar:   { marginBottom: '16px' },
  recuento:    { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: '12px', marginBottom: '16px' },
  recuentoItem: { display: 'flex', flexDirection: 'column', gap: '4px', padding: '14px 16px', background: 'var(--color-surface)', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0,0,0,0.06)' },
  recuentoEtiqueta: { fontSize: '12px', fontWeight: '700', color: 'var(--color-text-muted)', textTransform: 'uppercase', letterSpacing: '0.04em' },
  recuentoValor: { fontSize: '28px', color: 'var(--color-primary-strong)', lineHeight: 1.1 },
  recuentoDetalle: { fontSize: '12px', color: 'var(--color-text-muted)' },
  searchInput: { width: '100%', padding: '11px 16px', borderRadius: '8px', border: '1.5px solid var(--color-primary-soft)', fontSize: '14px', outline: 'none', background: 'var(--color-surface)', boxSizing: 'border-box' },
  msgBar:      { background: 'var(--color-success-soft)', border: '1px solid var(--color-success-soft)', color: 'var(--color-success)', padding: '12px 16px', borderRadius: '8px', marginBottom: '16px', fontSize: '14px' },
  errorBar:    { background: 'var(--color-danger-soft)', border: '1px solid color-mix(in srgb, var(--color-danger) 35%, var(--color-border))', color: 'var(--color-danger)', padding: '12px 16px', borderRadius: '8px', marginBottom: '16px', fontSize: '14px' },
  tableCard:   { background: 'var(--color-surface)', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0,0,0,0.06)', overflow: 'auto' },
  table:       { width: '100%', borderCollapse: 'collapse', tableLayout: 'fixed' },
  tableHead:   { background: 'var(--color-hero)' },
  th:          { color: 'var(--color-on-hero)', padding: '13px 14px', textAlign: 'left', fontSize: '13px', fontWeight: '600', whiteSpace: 'normal' },
  tr:          { borderBottom: '1px solid var(--color-surface-hover)' },
  td:          { padding: '12px 14px', fontSize: '13px', color: 'var(--color-text-primary)' },
  empty:       { textAlign: 'center', padding: '48px', color: 'var(--color-text-muted)', fontSize: '14px' },
  badge:       { padding: '4px 10px', borderRadius: '20px', fontSize: '12px', fontWeight: '600', whiteSpace: 'nowrap' },
  idBadge:     { background: 'var(--color-surface-hover)', color: 'var(--color-primary)', padding: '3px 8px', borderRadius: '6px', fontSize: '12px', fontWeight: '700' },
  code:        { background: 'var(--color-page-bg)', padding: '2px 6px', borderRadius: '4px', fontFamily: 'monospace', fontSize: '13px' },
  actions:     { display: 'flex', gap: '6px', flexWrap: 'wrap' },
  btnPrimary:  { background: 'linear-gradient(135deg, var(--color-primary), var(--color-primary-strong))', color: 'var(--color-on-primary)', border: 'none', borderRadius: '8px', padding: '10px 20px', cursor: 'pointer', fontSize: '14px', fontWeight: '600' },
  btnSecondary:{ background: 'var(--color-surface-hover)', color: 'var(--color-primary)', border: '1.5px solid var(--color-primary)', borderRadius: '8px', padding: '10px 20px', cursor: 'pointer', fontSize: '14px' },
  btnEdit:     { background: 'var(--color-info-soft)', color: 'var(--color-info)', border: 'none', borderRadius: '6px', padding: '6px 12px', cursor: 'pointer', fontSize: '12px' },
  btnDanger:   { background: 'var(--color-danger-soft)', color: 'var(--color-danger)', border: 'none', borderRadius: '6px', padding: '6px 12px', cursor: 'pointer', fontSize: '12px' },
  overlay:     { position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1000, padding: '20px' },
  modal:       { background: 'var(--color-surface)', borderRadius: '16px', padding: '24px', width: '100%', maxWidth: '680px', maxHeight: '90vh', overflowY: 'auto', boxShadow: '0 20px 60px rgba(0,0,0,0.3)' },
  modalTitle:  { color: 'var(--color-text-primary)', fontSize: '20px', fontWeight: '700', marginBottom: '18px', marginTop: 0, display: 'flex', alignItems: 'center', gap: '8px' },
  sectionLabel:{ fontSize: 'var(--font-size-xxs)', fontWeight: '700', color: 'var(--color-primary)', textTransform: 'uppercase', letterSpacing: '1px', margin: '0 0 12px', borderBottom: '1px solid var(--color-primary-soft)', paddingBottom: '6px' },
  grid2:       { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '12px', marginBottom: '14px' },
  input:       { padding: '10px 12px', borderRadius: '8px', border: '1.5px solid var(--color-primary-soft)', fontSize: '14px', outline: 'none', background: 'var(--color-surface)', color: 'var(--color-text-primary)', width: '100%', boxSizing: 'border-box' },
  modalActions:{ display: 'flex', gap: '12px', justifyContent: 'flex-end', marginTop: '18px' },
};