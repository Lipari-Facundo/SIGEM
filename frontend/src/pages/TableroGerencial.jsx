import { useEffect, useMemo, useState } from 'react';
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
import { ESTILOS_TABLA, encabezadoInforme, graficoBarras, graficoColumnas, nombreArchivo, pieInforme, tituloSeccion } from '../utils/pdf';
import './TableroGerencial.css';

const PESTANAS = [
  { id: 'incidentes', label: 'Incidentes' },
  { id: 'detalle', label: 'Detalle de incidentes' },
  { id: 'flota', label: 'Flota' },
  { id: 'insumos', label: 'Insumos y reposiciones' },
  { id: 'equipos', label: 'Equipos médicos' },
];

const ETIQUETA = {
  OPERATIVO: 'Operativo', EN_SERVICIO: 'En servicio', EN_TRASLADO: 'En traslado', EN_MANTENIMIENTO: 'En mantenimiento', FUERA_DE_SERVICIO: 'Fuera de servicio',
  FUNCIONANDO: 'Funcionando', AVERIADO: 'Averiado', BAJA: 'De baja', DISPONIBLE: 'Disponible', EN_USO: 'En uso',
  PENDIENTE: 'Pendiente', EN_PROCESO: 'En proceso', PARCIAL: 'Parcial', COMPLETADA: 'Completada',
  RECHAZADA: 'Rechazada', CANCELADA: 'Cancelada', PENDIENTE_REASIGNACION: 'Pend. reasignación',
  FINALIZADO: 'Finalizado', RECHAZADO: 'Rechazado', CANCELADO: 'Cancelado',
};
const etiqueta = (clave) => ETIQUETA[clave] || String(clave || '—').replaceAll('_', ' ').toLowerCase();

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

  const cambiarRango = (nuevoDesde, nuevoHasta) => {
    setDesde(nuevoDesde);
    setHasta(nuevoHasta);
    const invalido = nuevoDesde && nuevoHasta && nuevoDesde > nuevoHasta;
    if (!invalido && (nuevoDesde !== rango.desde || nuevoHasta !== rango.hasta)) {
      setCargando(true);
      setError('');
      setRango({ desde: nuevoDesde, hasta: nuevoHasta });
    }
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
      ['Emitido por', `${nombreCompleto(user) || user?.username || ''} (${user?.rol || ''})`],
    ]);
    const tabla = (cabecera, filas, tituloTabla) => {
      y = tituloSeccion(doc, tituloTabla, y);
      autoTable(doc, { ...ESTILOS_TABLA, startY: y, head: [cabecera], body: filas.length ? filas : [[{ content: 'Sin datos en el período', colSpan: cabecera.length }]], margin: { left: 14, right: 14, bottom: 20 } });
      y = doc.lastAutoTable.finalY + 10;
    };
    const barras = (tituloGrafico, datos, opciones) => { y = graficoBarras(doc, y, tituloGrafico, datos, opciones); };
    const diaCorto = (periodo) => (/^\d{4}-\d{2}-\d{2}$/.test(periodo) ? `${periodo.slice(8, 10)}/${periodo.slice(5, 7)}` : periodo);
    const contarPor = (lista, campo) => Object.entries(lista.reduce((acc, item) => {
      const clave = item[campo] || 'SIN_DATO';
      acc[clave] = (acc[clave] || 0) + 1;
      return acc;
    }, {})).map(([clave, valor]) => ({ clave, etiqueta: etiqueta(clave), valor }));

    if (pestana === 'incidentes') {
      tabla(['Indicador', 'Valor'], [
        ['Incidentes en el período', serie?.totalIncidents ?? 0],
        ['Promedio diario', serie?.averageIncidentsPerDay ?? 0],
        ['Día con más incidentes', serie?.peakIncidentDay && serie.peakIncidentDay !== 'N/A' ? formatearSoloFecha(serie.peakIncidentDay) : '—'],
        ['Motivo más frecuente', serie?.mostFrequentMotive || '—'],
        ['Móviles con incidentes', serie?.vehiclesWithIncidents ?? 0],
      ], 'Indicadores');
      y = graficoColumnas(doc, y, 'Incidentes por día', (serie?.overTime || []).map((d) => ({ etiqueta: diaCorto(d.period), valor: d.count })));
      barras('Motivos de llamada', (serie?.motives || []).map((m) => ({ etiqueta: m.name, valor: m.count })));
      barras('Móviles con más incidentes', (serie?.vehicles || []).map((v) => ({ etiqueta: v.name, valor: v.count })));
      tabla(['Motivo', 'Incidentes'], (serie?.motives || []).map((m) => [m.name, m.count]), 'Detalle: motivos de llamada');
      tabla(['Móvil', 'Incidentes'], (serie?.vehicles || []).map((v) => [v.name, v.count]), 'Detalle: móviles con más incidentes');
    } else if (pestana === 'detalle') {
      barras('Incidentes por prioridad', contarPor(incidentesEnRango, 'prioridad'), { porEstado: true });
      barras('Incidentes por estado', contarPor(incidentesEnRango, 'estado'));
      tabla(['N°', 'Fecha', 'Prioridad', 'Estado', 'Ubicación', 'Asignado a'], incidentesEnRango.map((inc) => [
        inc.numeroIncidente ?? inc.id, formatearFechaHora(inc.fechaAsignacion), inc.prioridad || '—',
        etiqueta(inc.estado), inc.ubicacion || '—', nombreCompleto(inc.asignadoA) || '—',
      ]), `Incidentes del período (${incidentesEnRango.length})`);
    } else if (pestana === 'flota') {
      barras('Distribución de la flota por estado', Object.entries(flota).map(([clave, n]) => ({ clave, etiqueta: etiqueta(clave), valor: Number(n) || 0 })), { porEstado: true });
      tabla(['Estado', 'Móviles'], Object.entries(flota).map(([estado, n]) => [etiqueta(estado), n]), `Estado de la flota (${porcentajeOperativo}% en servicio)`);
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
      barras('Insumos críticos: unidades que faltan', (ins.criticos || []).map((c) => ({ etiqueta: c.nombre, valor: c.faltan })), { vacio: 'No hay insumos bajo mínimo.' });
      barras('Reposiciones por estado (móviles + internas)', estadosReposicion(rep).map((e) => ({ clave: e, etiqueta: etiqueta(e), valor: (rep.movilesPorEstado?.[e] || 0) + (rep.internasPorEstado?.[e] || 0) })));
      tabla(['Insumo', 'Actual', 'Mínimo', 'Faltan'], (ins.criticos || []).map((c) => [c.nombre, c.actual, c.minimo, c.faltan]), 'Insumos críticos del depósito');
      tabla(['Estado', 'Pedidos de móviles', 'Solicitudes internas'], estadosReposicion(rep).map((e) => [etiqueta(e), rep.movilesPorEstado?.[e] || 0, rep.internasPorEstado?.[e] || 0]), 'Reposiciones por estado');
    } else if (pestana === 'equipos') {
      const eq = resumen?.equipos || {};
      barras('Equipos por estado', Object.entries(eq.porEstado || {}).map(([clave, n]) => ({ clave, etiqueta: etiqueta(clave), valor: Number(n) || 0 })));
      tabla(['Estado', 'Equipos'], Object.entries(eq.porEstado || {}).map(([estado, n]) => [etiqueta(estado), n]), `Equipos por estado (total ${eq.total ?? 0})`);
      tabla(['Equipo', 'N° de serie', 'Estado'], (eq.fueraDeServicio || []).map((e) => [e.nombre, e.numeroSerie || '—', etiqueta(e.estado)]), 'Equipos fuera de servicio');
    }

    pieInforme(doc, nombreCompleto(user) || user?.username);
    doc.save(nombreArchivo(`Tablero_${pestana}`));
  };

  const insumos = resumen?.insumos || {};
  const reposiciones = resumen?.reposiciones || {};
  const equipos = resumen?.equipos || {};

  return (
    <div className="tablero-page">
      <Sidebar />
      <main className="tablero-main">
        <header className="sigem-sticky-top tablero-header">
          <div className="tablero-header__titulo">
            <div>
              <p className="tablero-overline">Análisis ejecutivo</p>
              <h1>Tablero gerencial</h1>
              <p className="tablero-subtitulo">Período: <strong>{textoRango}</strong></p>
            </div>
            <button type="button" className="tablero-btn tablero-btn--primario" onClick={exportarPdf} disabled={cargando || Boolean(error)}>
              ⬇ Exportar informe PDF
            </button>
          </div>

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

          <Tabs items={PESTANAS} value={pestana} onChange={setPestana} ariaLabel="Secciones del tablero" />
        </header>

        <div className="tablero-contenido">
          {error && <div className="tablero-error" role="alert">{error}</div>}

          {pestana === 'incidentes' && <IncidentCharts startDate={rango.desde} endDate={rango.hasta} />}
          {pestana === 'detalle' && <MetricasUGL desde={rango.desde} hasta={rango.hasta} />}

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
                <BarrasPorcentaje titulo="Distribución por estado" datos={Object.entries(flota).map(([k, v]) => [etiqueta(k), Number(v) || 0])} />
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
                  filas={(insumos.criticos || []).map((c) => [c.nombre, c.actual, c.minimo, c.faltan])} vacio="No hay insumos bajo mínimo." />
                <TablaSimple titulo="Reposiciones por estado (período)" cabecera={['Estado', 'Móviles', 'Internas']}
                  filas={estadosReposicion(reposiciones).map((e) => [etiqueta(e), reposiciones.movilesPorEstado?.[e] || 0, reposiciones.internasPorEstado?.[e] || 0])} />
              </div>
            </section>
          )}

          {pestana === 'equipos' && (
            <section className="tablero-seccion">
              <div className="tablero-kpis">
                <KpiCard icon="🩺" label="Equipos registrados" value={equipos.total ?? 0} meta="Estado actual" />
                <KpiCard icon="✅" label="En servicio" value={(equipos.total ?? 0) - (equipos.porEstado?.EN_MANTENIMIENTO || 0) - (equipos.porEstado?.AVERIADO || 0) - (equipos.porEstado?.BAJA || 0)} meta="Excluye mantenimiento, averiados y bajas" />
                <KpiCard icon="🔧" label="En mantenimiento" value={equipos.porEstado?.EN_MANTENIMIENTO || 0} meta="Equipos" />
                <KpiCard icon="⚠️" label="Averiados" value={equipos.porEstado?.AVERIADO || 0} meta="Equipos" />
              </div>
              <div className="tablero-grilla">
                <BarrasPorcentaje titulo="Equipos por estado" datos={Object.entries(equipos.porEstado || {}).map(([k, v]) => [etiqueta(k), v])} />
                <TablaSimple titulo="Equipos fuera de servicio" cabecera={['Equipo', 'N° de serie', 'Estado']}
                  filas={(equipos.fueraDeServicio || []).map((e) => [e.nombre, e.numeroSerie || '—', etiqueta(e.estado)])} vacio="Todos los equipos están en servicio." />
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
          <table className="tablero-tabla">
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
