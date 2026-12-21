import { useEffect, useMemo, useRef, useState } from 'react';
import jsPDF from 'jspdf';
import autoTable from 'jspdf-autotable';
import Sidebar from '../components/Sidebar';
import Tabs from '../components/ui/Tabs';
import KpiCard from '../components/ui/KpiCard';
import IncidentCharts from '../components/dashboard/IncidentCharts';
import MetricasUGL from './MetricasUGL';
import { incidenteService, movilService, tableroService } from '../services/api';
import { useAuth } from '../context/AuthContext';
import { diaLocalServidor, enRangoDias, formatearFechaHora, formatearSoloFecha, haceDiasIso } from '../utils/fechas';
import { hoyIso } from '../utils/validaciones';
import Icono from '../components/ui/Icono';
import { bloquesDeTexto } from '../utils/textoIa';
import { ESTILOS_TABLA, bloqueTextoIa, encabezadoInforme, graficoBarras, graficoColumnas, nombreArchivo, pieInforme, tituloSeccion } from '../utils/pdf';
import { FILTROS_VACIOS, describirFiltros, etiquetaMovil, filtrarIncidentes, hayFiltrosActivos, serieDesdeIncidentes } from '../utils/tableroFiltros';
import { etiquetaEstado } from '../utils/estados';
import './TableroGerencial.css';
import EncabezadoSeccion from '../components/ui/EncabezadoSeccion';
import Button from '../components/ui/Button';
import AsistenteIa from '../components/asistente/AsistenteIa';

const PRIORIDADES = ['ALTA', 'MEDIA', 'BAJA'];
const AVISO_IA = 'Texto generado con IA a partir de datos agregados del período (sin datos de pacientes ni del personal). Verificá las cifras antes de decidir.';
const ETIQUETAS_FILTRO = { prioridad: 'Prioridad', movil: 'Móvil', estado: 'Estado', texto: 'Búsqueda', categoria: 'Categoría' };

const PESTANAS = [
  { id: 'incidentes', label: 'Incidentes' },
  { id: 'detalle', label: 'Detalle de incidentes' },
  { id: 'flota', label: 'Flota' },
  { id: 'insumos', label: 'Insumos y reposiciones' },
  { id: 'equipos', label: 'Equipos médicos' },
];

const ETIQUETA = {
  OPERATIVO: 'Operativo', EN_SERVICIO: 'En servicio', EN_TRASLADO: 'En traslado', EN_MANTENIMIENTO: 'En mantenimiento', FUERA_DE_SERVICIO: 'Fuera de servicio',
  FUNCIONANDO: 'Funcionando', AVERIADO: 'Averiado', BAJA: 'Baja', DISPONIBLE: 'Disponible', EN_USO: 'En uso', MANTENIMIENTO: 'Mantenimiento',
  PENDIENTE: 'Pendiente', EN_PROCESO: 'En proceso', PARCIAL: 'Parcial', COMPLETADA: 'Completada',
  RECHAZADA: 'Rechazada', CANCELADA: 'Cancelada', PENDIENTE_REASIGNACION: 'Pend. reasignación',
  FINALIZADO: 'Finalizado', RECHAZADO: 'Rechazado', CANCELADO: 'Cancelado',
};
const etiqueta = (clave) => ETIQUETA[clave] || etiquetaEstado(clave);
// La prioridad tiene su propio texto (no comparte claves con los estados)
const etiquetaPrioridad = (clave) => ({ ALTA: 'Alta', MEDIA: 'Media', BAJA: 'Baja' }[clave] || clave);

const PRESETS = [
  { dias: 7, label: '7 días' },
  { dias: 30, label: '30 días' },
  { dias: 90, label: '90 días' },
];

const nombreCompleto = (persona) => (persona ? `${persona.nombre || ''} ${persona.apellido || ''}`.trim() : '');

/** Tablero gerencial (DIR y ADM): reúne el Panel de dirección y Métricas UGL en pestañas con un filtro de fechas común. */
export default function TableroGerencial() {
  const { user } = useAuth();
  const [pestana, setPestana] = useState('incidentes');
  const [desde, setDesde] = useState(() => haceDiasIso(29));
  const [hasta, setHasta] = useState(() => hoyIso());
  const [resumen, setResumen] = useState(null);
  const [flota, setFlota] = useState({});
  const [serie, setSerie] = useState(null);
  const [incidentes, setIncidentes] = useState([]);
  const [error, setError] = useState('');
  const [cargando, setCargando] = useState(true);

  const rangoInvalido = Boolean(desde && hasta && desde > hasta);
  // Rango aplicado a los datos: con un rango inválido se mantiene el último válido.
  const [rango, setRango] = useState({ desde, hasta });
  // Resumen con IA: el botón se habilita solo si el servidor tiene la clave cargada
  const [iaHabilitada, setIaHabilitada] = useState(null);
  const [resumenIa, setResumenIa] = useState(null);
  const [generandoIa, setGenerandoIa] = useState(false);
  const [errorIa, setErrorIa] = useState('');
  // Asistente IA (solo DIR): la conversación vive en el componente y se borra al cerrarlo
  const [asistenteAbierto, setAsistenteAbierto] = useState(false);
  const esDirectivo = user?.rol === 'DIR';
  // Número del último pedido a la IA: una respuesta de un período anterior se descarta
  const pedidoIa = useRef(0);

  const cambiarRango = (nuevoDesde, nuevoHasta) => {
    setDesde(nuevoDesde);
    setHasta(nuevoHasta);
    const invalido = nuevoDesde && nuevoHasta && nuevoDesde > nuevoHasta;
    if (!invalido && (nuevoDesde !== rango.desde || nuevoHasta !== rango.hasta)) {
      setCargando(true);
      setError('');
      setRango({ desde: nuevoDesde, hasta: nuevoHasta });
      // El resumen corresponde a un período: al cambiarlo deja de valer (y se ignora el que esté en curso)
      pedidoIa.current += 1;
      setResumenIa(null);
      setErrorIa('');
      setGenerandoIa(false);
    }
  };

  useEffect(() => {
    let activo = true;
    tableroService.estadoIa()
      .then((res) => { if (activo) setIaHabilitada(Boolean(res.data?.habilitada)); })
      .catch(() => { if (activo) setIaHabilitada(false); });
    return () => { activo = false; };
  }, []);

  const resumirConIa = () => {
    const params = {};
    if (rango.desde) params.desde = rango.desde;
    if (rango.hasta) params.hasta = rango.hasta;
    const numero = ++pedidoIa.current;
    setGenerandoIa(true);
    setErrorIa('');
    tableroService.resumenIa(params)
      .then((res) => { if (numero === pedidoIa.current) setResumenIa(res.data); })
      .catch((e) => { if (numero === pedidoIa.current) setErrorIa(e.response?.data?.message || 'No se pudo generar el resumen con IA.'); })
      .finally(() => { if (numero === pedidoIa.current) setGenerandoIa(false); });
  };

  useEffect(() => {
    let activo = true;
    const params = {};
    if (rango.desde) params.desde = rango.desde;
    if (rango.hasta) params.hasta = rango.hasta;
    const paramsDashboard = {};
    if (rango.desde) paramsDashboard.startDate = rango.desde;
    if (rango.hasta) paramsDashboard.endDate = rango.hasta;
    Promise.all([
      tableroService.resumen(params),
      movilService.metricasEstado(),
      incidenteService.dashboard(paramsDashboard),
      incidenteService.listarTodos(),
    ])
      .then(([resumenRes, flotaRes, serieRes, incidentesRes]) => {
        if (!activo) return;
        setResumen(resumenRes.data || null);
        setFlota(flotaRes.data || {});
        setSerie(serieRes.data || null);
        setIncidentes(Array.isArray(incidentesRes.data) ? incidentesRes.data : []);
      })
      .catch((e) => {
        if (activo) setError(e.response?.data?.message || 'No se pudieron cargar los datos del tablero.');
      })
      .finally(() => {
        if (activo) setCargando(false);
      });
    return () => { activo = false; };
  }, [rango]);

  const aplicarPreset = (dias) => cambiarRango(haceDiasIso(dias - 1), hoyIso());
  const limpiarFiltro = () => cambiarRango('', '');

  const incidentesEnRango = useMemo(
    () => incidentes.filter((inc) => enRangoDias(diaLocalServidor(inc.fechaAsignacion), rango.desde, rango.hasta)),
    [incidentes, rango],
  );

  // ─── Filtros de la pestaña actual (se aplican en pantalla y en el PDF) ───
  const [filtros, setFiltros] = useState(FILTROS_VACIOS);
  const filtrosPestana = filtros[pestana] || {};
  const cambiarFiltro = (campo, valor) => setFiltros((prev) => ({ ...prev, [pestana]: { ...prev[pestana], [campo]: valor } }));
  const limpiarFiltrosPestana = () => setFiltros((prev) => ({ ...prev, [pestana]: FILTROS_VACIOS[pestana] }));

  const unicos = (lista) => [...new Set(lista.filter(Boolean))].sort((a, b) => String(a).localeCompare(String(b), 'es'));
  const opcionesMovil = useMemo(() => unicos(incidentesEnRango.map((inc) => etiquetaMovil(inc))), [incidentesEnRango]);
  const opcionesEstadoIncidente = useMemo(() => unicos(incidentesEnRango.map((inc) => inc.estado)), [incidentesEnRango]);

  const serieVista = useMemo(() => {
    if (!hayFiltrosActivos(filtros.incidentes)) return serie;
    const lista = filtrarIncidentes(incidentes, { desde: rango.desde, hasta: rango.hasta, ...filtros.incidentes });
    return serieDesdeIncidentes(lista, rango, serie || {});
  }, [serie, incidentes, rango, filtros.incidentes]);
  const incidentesDetalle = useMemo(
    () => filtrarIncidentes(incidentes, { desde: rango.desde, hasta: rango.hasta, ...filtros.detalle }),
    [incidentes, rango, filtros.detalle],
  );
  const flotaVista = filtros.flota.estado ? { [filtros.flota.estado]: flota[filtros.flota.estado] || 0 } : flota;

  const flotaTotal = Object.values(flota).reduce((total, n) => total + (Number(n) || 0), 0);
  // En servicio = todo lo que no está en mantenimiento ni fuera de servicio (incluye en servicio / en traslado).
  const flotaOperativa = flotaTotal - (Number(flota.EN_MANTENIMIENTO) || 0) - (Number(flota.FUERA_DE_SERVICIO) || 0);
  const porcentajeOperativo = flotaTotal ? Math.round((flotaOperativa / flotaTotal) * 100) : 0;

  const textoRango = rango.desde || rango.hasta
    ? `${rango.desde ? formatearSoloFecha(rango.desde) : 'inicio'} al ${rango.hasta ? formatearSoloFecha(rango.hasta) : 'hoy'}`
    : 'Todo el historial';

  // ─── Exportar PDF de la pestaña actual ─────────────────────────────
  const exportarPdf = () => {
    const titulo = PESTANAS.find((p) => p.id === pestana)?.label || 'Tablero';
    const doc = new jsPDF({ orientation: 'portrait', unit: 'mm', format: 'a4' });
    let y = encabezadoInforme(doc, `Tablero gerencial — ${titulo}`, [
      ['Período', textoRango],
      ['Filtros', describirFiltros(filtrosPestana, ETIQUETAS_FILTRO, (valor, campo) => {
        if (campo === 'prioridad') return etiquetaPrioridad(valor);
        return campo === 'movil' || campo === 'texto' ? valor : etiqueta(valor);
      })],
      ['Emitido por', `${nombreCompleto(user) || user?.username || ''} (${user?.rol || ''})`],
    ]);
    if (resumenIa?.resumen) {
      // El resumen cubre todo el período: con filtros de pestaña se aclara para no confundirlo con las tablas
      const tituloIa = hayFiltrosActivos(filtrosPestana)
        ? 'Resumen del período completo, sin los filtros de la pestaña (generado con IA)'
        : 'Resumen del período (generado con IA)';
      y = bloqueTextoIa(doc, y, tituloIa, resumenIa.resumen, AVISO_IA);
    }
    const tabla = (cabecera, filas, tituloTabla) => {
      y = tituloSeccion(doc, tituloTabla, y);
      autoTable(doc, { ...ESTILOS_TABLA, startY: y, head: [cabecera], body: filas.length ? filas : [[{ content: 'Sin datos en el período', colSpan: cabecera.length }]], margin: { left: 14, right: 14, bottom: 20 } });
      y = doc.lastAutoTable.finalY + 10;
    };
    const barras = (tituloGrafico, datos, opciones) => { y = graficoBarras(doc, y, tituloGrafico, datos, opciones); };
    const diaCorto = (periodo) => (/^\d{4}-\d{2}-\d{2}$/.test(periodo) ? `${periodo.slice(8, 10)}/${periodo.slice(5, 7)}` : periodo);
    const contarPor = (lista, campo, formatear = etiqueta) => Object.entries(lista.reduce((acc, item) => {
      const clave = item[campo] || 'SIN_DATO';
      acc[clave] = (acc[clave] || 0) + 1;
      return acc;
    }, {})).map(([clave, valor]) => ({ clave, etiqueta: formatear(clave), valor }));

    if (pestana === 'incidentes') {
      tabla(['Indicador', 'Valor'], [
        ['Incidentes en el período', serieVista?.totalIncidents ?? 0],
        ['Promedio diario', serieVista?.averageIncidentsPerDay ?? 0],
        ['Día con más incidentes', serieVista?.peakIncidentDay && serieVista.peakIncidentDay !== 'N/A' ? formatearSoloFecha(serieVista.peakIncidentDay) : '—'],
        ['Motivo más frecuente', serieVista?.mostFrequentMotive || '—'],
        ['Móviles con incidentes', serieVista?.vehiclesWithIncidents ?? 0],
      ], 'Indicadores');
      y = graficoColumnas(doc, y, 'Incidentes por día', (serieVista?.overTime || []).map((d) => ({ etiqueta: diaCorto(d.period), valor: d.count })));
      barras('Motivos de llamada', (serieVista?.motives || []).map((m) => ({ etiqueta: m.name, valor: m.count })));
      barras('Móviles con más incidentes', (serieVista?.vehicles || []).map((v) => ({ etiqueta: v.name, valor: v.count })));
      tabla(['Motivo', 'Incidentes'], (serieVista?.motives || []).map((m) => [m.name, m.count]), 'Detalle: motivos de llamada');
      tabla(['Móvil', 'Incidentes'], (serieVista?.vehicles || []).map((v) => [v.name, v.count]), 'Detalle: móviles con más incidentes');
    } else if (pestana === 'detalle') {
      barras('Incidentes por prioridad', contarPor(incidentesDetalle, 'prioridad', etiquetaPrioridad), { porEstado: true });
      barras('Incidentes por estado', contarPor(incidentesDetalle, 'estado'));
      tabla(['N°', 'Fecha', 'Prioridad', 'Estado', 'Ubicación', 'Asignado a'], incidentesDetalle.map((inc) => [
        inc.numeroIncidente ?? inc.id, formatearFechaHora(inc.fechaAsignacion), inc.prioridad || '—',
        etiqueta(inc.estado), inc.ubicacion || '—', nombreCompleto(inc.asignadoA) || '—',
      ]), `Incidentes del período (${incidentesDetalle.length})`);
    } else if (pestana === 'flota') {
      barras('Distribución de la flota por estado', Object.entries(flotaVista).map(([clave, n]) => ({ clave, etiqueta: etiqueta(clave), valor: Number(n) || 0 })), { porEstado: true });
      tabla(['Estado', 'Móviles'], Object.entries(flotaVista).map(([estado, n]) => [etiqueta(estado), n]), `Estado de la flota (${porcentajeOperativo}% en servicio)`);
      tabla(['Móvil', 'Incidentes'], (serie?.vehicles || []).map((v) => [v.name, v.count]), 'Móviles con más incidentes en el período');
    } else if (pestana === 'insumos') {
      const ins = resumen?.insumos || {};
      const rep = resumen?.reposiciones || {};
      tabla(['Indicador', 'Valor'], [
        ['Insumos en depósito', ins.totalInsumos ?? 0],
        ['Bajo mínimo', ins.bajoMinimo ?? 0],
        ['Sin stock', ins.sinStock ?? 0],
        ['Pedidos de reposición de móviles', rep.totalMoviles ?? 0],
        ['Solicitudes internas', rep.totalInternas ?? 0],
        ['Tiempo promedio de atención (horas)', rep.horasPromedioAtencion ?? 0],
      ], 'Indicadores');
      barras('Insumos críticos: unidades que faltan', criticosVista.map((c) => ({ etiqueta: c.nombre, valor: c.faltan })), { vacio: 'No hay insumos bajo mínimo.' });
      barras('Reposiciones por estado (móviles + internas)', estadosReposicionVista.map((e) => ({ clave: e, etiqueta: etiqueta(e), valor: (rep.movilesPorEstado?.[e] || 0) + (rep.internasPorEstado?.[e] || 0) })));
      tabla(['Insumo', 'Actual', 'Mínimo', 'Faltan'], criticosVista.map((c) => [c.nombre, c.actual, c.minimo, c.faltan]), 'Insumos críticos del depósito');
      tabla(['Estado', 'Pedidos de móviles', 'Solicitudes internas'], estadosReposicionVista.map((e) => [etiqueta(e), rep.movilesPorEstado?.[e] || 0, rep.internasPorEstado?.[e] || 0]), 'Reposiciones por estado');
    } else if (pestana === 'equipos') {
      const eq = resumen?.equipos || {};
      barras('Equipos por estado', equiposPorEstadoVista.map(([clave, n]) => ({ clave, etiqueta: etiqueta(clave), valor: Number(n) || 0 })));
      tabla(['Estado', 'Equipos'], equiposPorEstadoVista.map(([estado, n]) => [etiqueta(estado), n]), `Equipos por estado (total ${eq.total ?? 0})`);
      tabla(['Equipo', 'N° de serie', 'Estado'], fueraDeServicioVista.map((e) => [e.nombre, e.numeroSerie || '—', etiqueta(e.estado)]), 'Equipos fuera de servicio');
    }

    pieInforme(doc, nombreCompleto(user) || user?.username);
    doc.save(nombreArchivo(`Tablero_${pestana}`));
  };

  const insumos = resumen?.insumos || {};
  const reposiciones = resumen?.reposiciones || {};
  const equipos = resumen?.equipos || {};
  // El servidor manda todos los críticos: sin filtro se muestran los 15 más urgentes, con categoría todos los de esa categoría
  const criticosVista = filtros.insumos.categoria
    ? (insumos.criticos || []).filter((c) => c.categoria === filtros.insumos.categoria)
    : (insumos.criticos || []).slice(0, 15);
  const estadosReposicionVista = estadosReposicion(reposiciones).filter((e) => !filtros.insumos.estado || e === filtros.insumos.estado);
  const equiposPorEstadoVista = Object.entries(equipos.porEstado || {}).filter(([estado]) => !filtros.equipos.estado || estado === filtros.equipos.estado);
  const consultaEquipo = filtros.equipos.texto.trim().toLowerCase();
  const fueraDeServicioVista = (equipos.fueraDeServicio || []).filter((e) => (!filtros.equipos.estado || e.estado === filtros.equipos.estado)
    && (!consultaEquipo || `${e.nombre || ''} ${e.numeroSerie || ''}`.toLowerCase().includes(consultaEquipo)));

  // Controles de filtro de cada pestaña, junto al rango de fechas
  const selectFiltro = (campo, etiquetaCampo, opciones, formatear = etiqueta) => (
    <label key={campo}>
      {etiquetaCampo}
      <select value={filtrosPestana[campo] || ''} onChange={(e) => cambiarFiltro(campo, e.target.value)}>
        <option value="">Todos</option>
        {opciones.map((op) => <option key={op} value={op}>{formatear(op)}</option>)}
      </select>
    </label>
  );
  const textoFiltro = (campo, etiquetaCampo, placeholder) => (
    <label key={campo}>
      {etiquetaCampo}
      <input type="search" value={filtrosPestana[campo] || ''} placeholder={placeholder} onChange={(e) => cambiarFiltro(campo, e.target.value)} />
    </label>
  );
  const sinFormato = (valor) => valor;
  const CONTROLES = {
    incidentes: () => [selectFiltro('prioridad', 'Prioridad', PRIORIDADES, etiquetaPrioridad), selectFiltro('movil', 'Móvil', opcionesMovil, sinFormato)],
    detalle: () => [selectFiltro('prioridad', 'Prioridad', PRIORIDADES, etiquetaPrioridad), selectFiltro('estado', 'Estado', opcionesEstadoIncidente),
      textoFiltro('texto', 'Buscar', 'Motivo, ubicación, asignado o paciente')],
    flota: () => [selectFiltro('estado', 'Estado del móvil', Object.keys(flota))],
    insumos: () => [selectFiltro('categoria', 'Categoría', [...new Set((insumos.criticos || []).map((c) => c.categoria).filter(Boolean))].sort()),
      selectFiltro('estado', 'Estado de reposición', estadosReposicion(reposiciones))],
    equipos: () => [selectFiltro('estado', 'Estado del equipo', Object.keys(equipos.porEstado || {})), textoFiltro('texto', 'Buscar', 'Equipo o N° de serie')],
  };

  return (
    <div className="tablero-page">
      <Sidebar />
      {esDirectivo && asistenteAbierto && (
        <AsistenteIa desde={rango.desde} hasta={rango.hasta} iaHabilitada={iaHabilitada}
          onCerrar={() => setAsistenteAbierto(false)} />
      )}
      <main className="tablero-main">
        <div className="sigem-sticky-top tablero-header">
          <EncabezadoSeccion
            fijo={false}
            className="tablero-encabezado"
            antetitulo="Análisis ejecutivo"
            titulo="Tablero gerencial"
            descripcion={<>Período: <strong>{textoRango}</strong></>}
            acciones={<>
              <Button onClick={exportarPdf} disabled={cargando || Boolean(error)}>Exportar informe PDF</Button>
              <Button
                variant="secondary"
                onClick={resumirConIa}
                disabled={!iaHabilitada || generandoIa || cargando || Boolean(error)}
                title={iaHabilitada === false ? 'La IA no está configurada en el servidor' : 'Resume el período con IA (también sale en el PDF)'}
              >
                <Icono nombre="chispa" tamano={16} />
                {generandoIa ? 'Generando…' : 'Resumir con IA'}
              </Button>
              {esDirectivo && (
                <Button variant="secondary" onClick={() => setAsistenteAbierto(true)} aria-expanded={asistenteAbierto}>
                  <Icono nombre="chispa" tamano={16} />
                  Asistente IA
                </Button>
              )}
            </>}
          />

          <div className="tablero-filtro" role="group" aria-label="Filtro de fechas">
            <label>
              Desde
              <input type="date" value={desde} max={hasta || hoyIso()} onChange={(e) => cambiarRango(e.target.value, hasta)}
                className={rangoInvalido ? 'campo-invalido' : undefined} aria-invalid={rangoInvalido} />
            </label>
            <label>
              Hasta
              <input type="date" value={hasta} min={desde || undefined} max={hoyIso()} onChange={(e) => cambiarRango(desde, e.target.value)}
                className={rangoInvalido ? 'campo-invalido' : undefined} aria-invalid={rangoInvalido} />
            </label>
            <div className="tablero-filtro__presets">
              {PRESETS.map((p) => (
                <button key={p.dias} type="button" className="tablero-btn" onClick={() => aplicarPreset(p.dias)}>{p.label}</button>
              ))}
              <button type="button" className="tablero-btn tablero-btn--limpiar" onClick={limpiarFiltro} disabled={!desde && !hasta}>
                Limpiar filtro
              </button>
            </div>
            {rangoInvalido && <small className="campo-error" role="alert">La fecha "desde" no puede ser posterior a "hasta".</small>}
          </div>

          <div className="tablero-filtro tablero-filtro--pestana" role="group" aria-label="Filtros de la pestaña">
            {CONTROLES[pestana]?.()}
            <button type="button" className="tablero-btn tablero-btn--limpiar" onClick={limpiarFiltrosPestana} disabled={!hayFiltrosActivos(filtrosPestana)}>
              Limpiar filtros
            </button>
          </div>

          <Tabs items={PESTANAS} value={pestana} onChange={setPestana} ariaLabel="Secciones del tablero" />
        </div>

        <div className="tablero-contenido">
          {error && <div className="tablero-error" role="alert">{error}</div>}
          {errorIa && <div className="tablero-error" role="alert">{errorIa}</div>}
          {(generandoIa || resumenIa) && (
            <section className="tablero-ia" aria-live="polite" aria-busy={generandoIa}>
              <div className="tablero-ia__cabecera">
                <h2><Icono nombre="chispa" tamano={18} /> Resumen con IA</h2>
                {resumenIa && !generandoIa && (
                  <button type="button" className="tablero-ia__cerrar" onClick={() => setResumenIa(null)} aria-label="Cerrar resumen">
                    <Icono nombre="cerrar" tamano={16} />
                  </button>
                )}
              </div>
              {generandoIa ? (
                <div className="tablero-ia__cargando" aria-label="Generando resumen">
                  <span /><span /><span />
                </div>
              ) : (
                <div className="tablero-ia__texto">
                  {bloquesDeTexto(resumenIa.resumen).map((bloque, i) => {
                    if (bloque.tipo === 'titulo') return <h3 key={i}>{bloque.texto}</h3>;
                    if (bloque.tipo === 'lista') return <ul key={i}>{bloque.items.map((item, j) => <li key={j}>{item}</li>)}</ul>;
                    return <p key={i}>{bloque.texto}</p>;
                  })}
                </div>
              )}
              <p className="tablero-ia__aviso">
                {AVISO_IA}
                {resumenIa?.generadoEn && !generandoIa && ` Generado el ${formatearFechaHora(resumenIa.generadoEn)}.`}
              </p>
            </section>
          )}

          {pestana === 'incidentes' && <IncidentCharts startDate={rango.desde} endDate={rango.hasta} filtros={filtros.incidentes} />}
          {pestana === 'detalle' && <MetricasUGL desde={rango.desde} hasta={rango.hasta} filtros={filtros.detalle} />}

          {pestana === 'flota' && (
            <section className="tablero-seccion">
              <div className="tablero-kpis">
                <KpiCard icon="🚑" label="Móviles registrados" value={flotaTotal} meta="Flota" />
                <KpiCard icon="✅" label="En servicio" value={flotaOperativa} meta={`${porcentajeOperativo}% de la flota`} />
                <KpiCard icon="🔧" label="En mantenimiento" value={Number(flota.EN_MANTENIMIENTO) || 0} meta="Flota" />
                <KpiCard icon="⛔" label="Fuera de servicio" value={Number(flota.FUERA_DE_SERVICIO) || 0} meta="Flota" />
              </div>
              <div className="tablero-grilla">
                <TablaSimple titulo="Móviles con más incidentes en el período" cabecera={['Móvil', 'Incidentes']}
                  filas={(serie?.vehicles || []).map((v) => [v.name, v.count])} />
                <BarrasPorcentaje titulo="Distribución por estado" datos={Object.entries(flotaVista).map(([k, v]) => [etiqueta(k), Number(v) || 0])} />
              </div>
            </section>
          )}

          {pestana === 'insumos' && (
            <section className="tablero-seccion">
              <div className="tablero-kpis">
                <KpiCard icon="📦" label="Insumos en depósito" value={insumos.totalInsumos ?? 0} meta="Estado actual" />
                <KpiCard icon="⚠️" label="Bajo mínimo" value={insumos.bajoMinimo ?? 0} meta={`${insumos.sinStock ?? 0} sin stock`} />
                <KpiCard icon="🧾" label="Pedidos de reposición" value={reposiciones.totalMoviles ?? 0} meta={`${reposiciones.totalInternas ?? 0} solicitudes internas`} />
                <KpiCard icon="⏱️" label="Atención promedio" value={`${reposiciones.horasPromedioAtencion ?? 0} h`} meta="Pedido → completado" />
              </div>
              <div className="tablero-grilla">
                <TablaSimple titulo="Insumos críticos del depósito (estado actual)" cabecera={['Insumo', 'Actual', 'Mínimo', 'Faltan']}
                  filas={criticosVista.map((c) => [c.nombre, c.actual, c.minimo, c.faltan])} vacio={filtros.insumos.categoria ? 'No hay insumos bajo mínimo en esa categoría.' : 'No hay insumos bajo mínimo.'} />
                <TablaSimple titulo="Reposiciones por estado (período)" cabecera={['Estado', 'Móviles', 'Internas']}
                  filas={estadosReposicionVista.map((e) => [etiqueta(e), reposiciones.movilesPorEstado?.[e] || 0, reposiciones.internasPorEstado?.[e] || 0])} />
              </div>
            </section>
          )}

          {pestana === 'equipos' && (
            <section className="tablero-seccion">
              <div className="tablero-kpis">
                <KpiCard icon="🩺" label="Equipos registrados" value={equipos.total ?? 0} meta="Estado actual" />
                <KpiCard icon="✅" label="En servicio" value={(equipos.porEstado?.OPERATIVO || 0) + (equipos.porEstado?.DISPONIBLE || 0)} meta="Operativos y disponibles" />
                <KpiCard icon="🔧" label="En mantenimiento" value={equipos.porEstado?.MANTENIMIENTO || 0} meta="Equipos" />
                <KpiCard icon="⚠️" label="Averiados" value={equipos.porEstado?.AVERIADO || 0} meta="Equipos" />
              </div>
              <div className="tablero-grilla">
                <BarrasPorcentaje titulo="Equipos por estado" datos={equiposPorEstadoVista.map(([k, v]) => [etiqueta(k), v])} />
                <TablaSimple titulo="Equipos fuera de servicio" cabecera={['Equipo', 'N° de serie', 'Estado']}
                  filas={fueraDeServicioVista.map((e) => [e.nombre, e.numeroSerie || '—', etiqueta(e.estado)])} vacio="Todos los equipos están en servicio." />
              </div>
            </section>
          )}
        </div>
      </main>
    </div>
  );
}

function estadosReposicion(reposiciones) {
  return [...new Set([...Object.keys(reposiciones.movilesPorEstado || {}), ...Object.keys(reposiciones.internasPorEstado || {})])];
}

function TablaSimple({ titulo, cabecera, filas, vacio = 'Sin datos en el período.' }) {
  return (
    <article className="tablero-tarjeta">
      <h2>{titulo}</h2>
      {filas.length === 0 ? <p className="tablero-vacio">{vacio}</p> : (
        <div className="tablero-tabla-scroll">
          <table className="tablero-tabla tabla-apilable">
            <thead><tr>{cabecera.map((c) => <th key={c}>{c}</th>)}</tr></thead>
            <tbody>
              {filas.map((fila, i) => (
                <tr key={i}>{fila.map((celda, j) => <td key={j}>{celda}</td>)}</tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </article>
  );
}

function BarrasPorcentaje({ titulo, datos }) {
  const total = datos.reduce((suma, [, valor]) => suma + valor, 0);
  return (
    <article className="tablero-tarjeta">
      <h2>{titulo}</h2>
      {total === 0 ? <p className="tablero-vacio">Sin datos.</p> : (
        <ul className="tablero-barras">
          {datos.filter(([, valor]) => valor > 0).map(([nombre, valor]) => {
            const porcentaje = Math.round((valor / total) * 100);
            return (
              <li key={nombre}>
                <span className="tablero-barras__nombre">{nombre}</span>
                <span className="tablero-barras__pista"><span style={{ width: `${porcentaje}%` }} /></span>
                <span className="tablero-barras__valor">{valor} ({porcentaje}%)</span>
              </li>
            );
          })}
        </ul>
      )}
    </article>
  );
}
