import React, { useEffect, useMemo, useState } from 'react';
import {
  Bar,
  BarChart as RechartsBarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import './IncidentCharts.css';
import ChartCard from './ChartCard';
import KpiSummary from './KpiSummary';
import { incidenteService, movilService } from '../../services/api';
import { filtrarIncidentes, hayFiltrosActivos, serieDesdeIncidentes } from '../../utils/tableroFiltros';
import { diaLocalServidor, enRangoDias } from '../../utils/fechas';
import { paletaGrafico } from '../../utils/chartColors';
import { useTema } from '../../context/TemaContext';
import { etiquetaEstado } from '../../utils/estados';


// "2026-10-22" → "22/10/2026" (el resto de los textos se muestran tal cual)
const diaLegible = (dia) => {
  const partes = /^(\d{4})-(\d{2})-(\d{2})$/.exec(dia || '');
  return partes ? `${partes[3]}/${partes[2]}/${partes[1]}` : (dia ?? '-');
};

function CustomTooltip({ active, payload }) {
  if (!active || !payload?.length) return null;
  const item = payload[0];
  const label = item.payload?.name || item.payload?.label || item.name || 'Sin etiqueta';
  const value = Number(item.value) || 0;

  return (
    <div style={S.tooltip}>
      <strong>{label}</strong>
      <span>{value}</span>
    </div>
  );
}

/** Incidentes por día: se adapta al ancho y saltea etiquetas del eje cuando hay muchos días. */
function SerieTemporal({ data }) {
  const C = paletaGrafico(useTema().tema);
  const muchos = data.length > 20;
  return (
    <div style={S.responsiveChart} role="img" aria-label="Incidentes por día en el rango seleccionado">
      <ResponsiveContainer width="100%" height={240}>
        <RechartsBarChart data={data} margin={{ top: 8, right: 8, left: -18, bottom: 4 }}>
          <CartesianGrid vertical={false} stroke={C.grilla} />
          <XAxis
            dataKey="label"
            interval="preserveStartEnd"
            minTickGap={14}
            tickLine={false}
            tick={{ fill: C.eje, fontSize: 11 }}
          />
          <YAxis allowDecimals={false} axisLine={false} tickLine={false} tick={{ fill: C.eje, fontSize: 11 }} />
          <Tooltip content={<CustomTooltip />} cursor={{ fill: C.cursor }} />
          <Bar dataKey="value" name="Incidentes" fill={C.primario} radius={[4, 4, 0, 0]} maxBarSize={muchos ? 14 : 36} />
        </RechartsBarChart>
      </ResponsiveContainer>
    </div>
  );
}

function HorizontalBarChart({ data, ariaLabel }) {
  const C = paletaGrafico(useTema().tema);
  return (
    <div style={S.responsiveChart} role="img" aria-label={ariaLabel}>
      <ResponsiveContainer width="100%" height={250}>
        <RechartsBarChart data={data} layout="vertical" margin={{ top: 8, right: 12, left: 4, bottom: 8 }}>
          <CartesianGrid horizontal={false} vertical stroke={C.grilla} />
          <XAxis
            type="number"
            allowDecimals={false}
            axisLine={false}
            tickLine={false}
            tick={{ fill: C.eje, fontSize: 11 }}
          />
          <YAxis
            type="category"
            dataKey="label"
            width={124}
            axisLine={false}
            tickLine={false}
            tick={{ fill: C.texto, fontSize: 11 }}
          />
          <Tooltip content={<CustomTooltip />} cursor={{ fill: C.cursor }} />
          <Bar dataKey="value" radius={[0, 5, 5, 0]} barSize={18}>
            {/* Un color por categoría, para distinguir cada barra de un vistazo */}
            {data.map((entry, indice) => (
              <Cell key={entry.label} fill={C.serie(indice)} />
            ))}
          </Bar>
        </RechartsBarChart>
      </ResponsiveContainer>
    </div>
  );
}

function DoughnutChart({ data, ariaLabel }) {
  const C = paletaGrafico(useTema().tema);
  return (
    <div style={S.doughnutChart} role="img" aria-label={ariaLabel}>
      <ResponsiveContainer width="100%" height={250}>
        <PieChart>
          <Pie data={data} dataKey="value" nameKey="name" innerRadius="52%" outerRadius="78%" paddingAngle={3}>
            {data.map((entry, index) => (
              <Cell key={entry.name} fill={C.colorDe(entry.clave, index)} />
            ))}
          </Pie>
          <Tooltip content={<CustomTooltip />} />
        </PieChart>
      </ResponsiveContainer>
      <div style={S.doughnutLegend} aria-label="Referencias del gráfico">
        {data.map((entry, index) => (
          <span key={entry.name} style={S.legendItem}>
            <span style={{ ...S.legendDot, background: C.colorDe(entry.clave, index) }} />
            {entry.name}
          </span>
        ))}
      </div>
    </div>
  );
}

function SkeletonCard() {
  return <div style={S.skeletonCard} />;
}

/** Gráficos de incidentes del Tablero gerencial. El rango ("YYYY-MM-DD", vacío = sin límite) lo maneja el tablero. */
export default function IncidentCharts({ startDate = '', endDate = '', filtros = {} }) {
  const C = paletaGrafico(useTema().tema);
  const [series, setSeries] = useState(null);
  const [fleetStatus, setFleetStatus] = useState({});
  const [incidents, setIncidents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    let mounted = true;
    const load = async () => {
      setError('');
      setLoading(true);
      try {
        const params = {};
        if (startDate) params.startDate = startDate;
        if (endDate) params.endDate = endDate;
        const [dashboardRes, fleetRes, incidentsRes] = await Promise.all([
          incidenteService.dashboard(params),
          movilService.metricasEstado(),
          incidenteService.listarTodos(),
        ]);
        if (mounted) {
          setSeries(dashboardRes.data);
          setFleetStatus(fleetRes.data || {});
          setIncidents(incidentsRes.data || []);
        }
      } catch {
        if (mounted) setError('No se pudieron cargar los datos del dashboard.');
      } finally {
        if (mounted) setLoading(false);
      }
    };
    load();
    return () => {
      mounted = false;
    };
  }, [startDate, endDate]);

  // Con filtros de la pestaña (prioridad, móvil) los gráficos se recalculan desde los incidentes cargados
  const filtrosActivos = hayFiltrosActivos(filtros);
  const { prioridad = '', movil = '' } = filtros;
  const incidentesFiltrados = useMemo(
    () => (filtrosActivos ? filtrarIncidentes(incidents, { prioridad, movil }) : incidents),
    [filtrosActivos, incidents, prioridad, movil],
  );
  const seriesVista = useMemo(() => {
    if (!series || !filtrosActivos) return series;
    return serieDesdeIncidentes(
      filtrarIncidentes(incidentesFiltrados, { desde: startDate, hasta: endDate }),
      { desde: startDate, hasta: endDate },
      series,
    );
  }, [series, filtrosActivos, incidentesFiltrados, startDate, endDate]);

  const kpis = useMemo(() => {
    if (!seriesVista) return [];
    const series = seriesVista;
    return [
      {
        icon: '🚨',
        title: 'Incidentes totales',
        value: series.totalIncidents ?? 0,
        subtitle: 'Registrados en el período',
      },
      {
        icon: '🚘',
        title: 'Móviles activos',
        value: series.activeVehicles ?? 0,
        subtitle: 'Vehículos operativos',
      },
      {
        icon: '📍',
        title: 'Móviles con incidentes',
        value: series.vehiclesWithIncidents ?? 0,
        subtitle: 'Con eventos en el período',
      },
      {
        icon: '📊',
        title: 'Promedio diario',
        value: series.averageIncidentsPerDay ?? 0,
        subtitle: 'Incidentes por día',
      },
      {
        icon: '🔥',
        title: 'Motivo más frecuente',
        value: series.mostFrequentMotive ?? 'No disponible',
        subtitle: 'Motivo principal',
      },
      {
        icon: '📅',
        title: 'Día pico',
        value: series.peakIncidentDay ?? 'No disponible',
        subtitle: 'Mayor actividad del período',
      },
    ];
  }, [seriesVista]);

  const lineData = useMemo(() => {
    if (!seriesVista?.overTime?.length) return [];
    return seriesVista.overTime.map((item) => ({ label: item.period, value: item.count }));
  }, [seriesVista]);

  const vehicles = useMemo(() => {
    if (!seriesVista?.vehicles?.length) return [];
    return seriesVista.vehicles.slice(0, 6).map((item) => ({ label: item.name, value: item.count }));
  }, [seriesVista]);

  const motives = useMemo(() => {
    if (!seriesVista?.motives?.length) return [];
    return seriesVista.motives.slice(0, 6).map((item) => ({ label: item.name, value: item.count }));
  }, [seriesVista]);

  const fleetStatusData = useMemo(() => Object.entries(fleetStatus).map(([status, value]) => ({
    clave: status,
    name: etiquetaEstado(status),
    value: Number(value) || 0,
  })).filter((item) => item.value > 0), [fleetStatus]);

  const incidentsByPriority = useMemo(() => {
    const grouped = new Map();
    incidentesFiltrados.forEach((incident) => {
      const date = diaLocalServidor(incident.fechaAsignacion);
      if (!date || !enRangoDias(date, startDate, endDate)) return;
      if (!grouped.has(date)) grouped.set(date, { date, ALTA: 0, MEDIA: 0, BAJA: 0 });
      const priority = incident.prioridad;
      if (priority && priority in grouped.get(date)) grouped.get(date)[priority] += 1;
    });
    return [...grouped.values()].sort((first, second) => first.date.localeCompare(second.date)).map((item) => ({
      ...item,
      label: new Date(`${item.date}T00:00:00`).toLocaleDateString('es-AR', { day: '2-digit', month: '2-digit' }),
    }));
  }, [incidentesFiltrados, startDate, endDate]);

  return (
    <div style={S.container}>
      {error ? <div style={S.errorBanner}>{error}</div> : null}

      <section className="kpi-summary-wrapper" aria-label="Resumen de indicadores">
        {loading ? Array.from({ length: 4 }).map((_, index) => <SkeletonCard key={index} />) : <KpiSummary items={kpis.slice(0, 4)} className="kpi-summary-grid" itemClassName="col-span-1" />}
      </section>

      <section className="dashboard-grid">
        <div className="dashboard-col dashboard-col-8">
          <ChartCard title="Incidentes a lo largo del tiempo" description="Tendencia de incidentes por día en el rango seleccionado." loading={loading}>
            {loading ? <SkeletonCard /> : lineData.length ? (
              <SerieTemporal data={lineData} />
            ) : <div style={S.empty}>No hay datos para este rango.</div>}
          </ChartCard>
        </div>

        <div className="dashboard-col dashboard-col-4">
          <ChartCard title="Hallazgo clave" description="Puntos de atención rápida">
            <div style={S.insightList}>
              <div style={S.insightItem}>
                <span style={S.insightLabel}>Incidentes totales</span>
                <strong style={S.insightValue}>{seriesVista?.totalIncidents ?? '-'}</strong>
              </div>
              <div style={S.insightItem}>
                <span style={S.insightLabel}>Motivo principal</span>
                <strong style={S.insightValue}>{seriesVista?.mostFrequentMotive ?? '-'}</strong>
              </div>
              <div style={S.insightItem}>
                <span style={S.insightLabel}>Día de mayor presión</span>
                <strong style={S.insightValue}>{diaLegible(seriesVista?.peakIncidentDay)}</strong>
              </div>
            </div>
          </ChartCard>
        </div>

        <div className="dashboard-col dashboard-col-6">
          <ChartCard title="Motivos de llamada" description="Los motivos más comunes de llamadas en el periodo." loading={loading}>
            {loading ? <SkeletonCard /> : motives.length ? <HorizontalBarChart data={motives} ariaLabel="Comparación de motivos de incidentes" /> : <div style={S.empty}>No hay datos para este rango.</div>}
          </ChartCard>
        </div>

        <div className="dashboard-col dashboard-col-6">
          <ChartCard title="Vehículos con más incidentes" description="Top móviles por volumen de registros." loading={loading}>
            {loading ? <SkeletonCard /> : vehicles.length ? <HorizontalBarChart data={vehicles} ariaLabel="Vehículos con más incidentes" /> : <div style={S.empty}>No hay datos para este rango.</div>}
          </ChartCard>
        </div>

        <div className="dashboard-col dashboard-col-4">
          <ChartCard title="Estado de la flota" description="Distribución actual de los móviles por estado." loading={loading}>
            {loading ? <SkeletonCard /> : fleetStatusData.length ? (
              <DoughnutChart data={fleetStatusData} ariaLabel="Distribución del estado de la flota" />
            ) : <div style={S.empty}>No hay datos de la flota.</div>}
          </ChartCard>
        </div>

        <div className="dashboard-col dashboard-col-8">
          <ChartCard title="Incidentes por prioridad" description="Registros diarios apilados en el rango seleccionado." loading={loading}>
            {loading ? <SkeletonCard /> : incidentsByPriority.length ? (
              <div style={S.rechartsFrame}>
                <ResponsiveContainer width="100%" height={260}>
                  <RechartsBarChart data={incidentsByPriority} margin={{ top: 8, right: 12, left: -12, bottom: 8 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke={C.grilla} />
                    <XAxis dataKey="label" tick={{ fill: C.eje, fontSize: 11 }} />
                    <YAxis allowDecimals={false} tick={{ fill: C.eje, fontSize: 11 }} />
                    <Tooltip content={<CustomTooltip />} cursor={{ fill: C.cursor }} />
                    <Legend wrapperStyle={S.legend} />
                    <Bar dataKey="ALTA" name="Alta" stackId="priority" fill={C.estado.ALTA} />
                    <Bar dataKey="MEDIA" name="Media" stackId="priority" fill={C.estado.MEDIA} />
                    <Bar dataKey="BAJA" name="Baja" stackId="priority" fill={C.estado.BAJA} radius={[4, 4, 0, 0]} />
                  </RechartsBarChart>
                </ResponsiveContainer>
              </div>
            ) : <div style={S.empty}>No hay incidentes para este rango.</div>}
          </ChartCard>
        </div>
      </section>
    </div>
  );
}

const S = {
  container: { display: 'grid', gap: 'var(--spacing-5)', padding: '0 0 var(--spacing-5)', width: '100%', maxWidth: '100%', overflow: 'hidden' },
  topRow: { display: 'grid', gridTemplateColumns: '1.4fr 0.95fr', gap: 'var(--spacing-5)', alignItems: 'start' },
  summaryColumn: { display: 'grid', gap: 'var(--spacing-3)' },
  sectionTitle: { margin: 0, fontSize: 'var(--font-size-3xl)', fontWeight: 800, color: 'var(--color-text-primary)' },
  sectionText: { margin: 0, fontSize: 'var(--font-size-sm)', lineHeight: 1.7, color: 'var(--color-text-secondary)', maxWidth: '700px' },
  filterPanel: { background: 'var(--color-surface)', borderRadius: 'var(--radius-lg)', border: '1px solid var(--color-border)', boxShadow: 'var(--shadow-sm)', padding: 'var(--spacing-4)', display: 'grid', gap: 'var(--spacing-3)' },
  filterRow: { display: 'grid', gap: 'var(--spacing-2)' },
  filterLabel: { fontSize: '0.72rem', fontWeight: 700, color: 'var(--color-text-secondary)', textTransform: 'uppercase', letterSpacing: '0.06em' },
  filterInput: { width: '100%', padding: '0.7rem 0.8rem', borderRadius: 'var(--radius-md)', border: '1px solid var(--color-border)', fontSize: 'var(--font-size-sm)', color: 'var(--color-text-primary)' },
  presetGroup: { display: 'grid', gridTemplateColumns: 'repeat(3, minmax(0, 1fr))', gap: 'var(--spacing-2)' },
  presetButton: { appearance: 'none', background: 'var(--color-primary)', border: 'none', borderRadius: 'var(--radius-md)', color: 'var(--color-on-primary)', padding: '0.65rem 0.75rem', fontWeight: 700, cursor: 'pointer', fontSize: '0.78rem' },
  errorBanner: { padding: '0.9rem 1rem', borderRadius: 'var(--radius-md)', background: 'var(--color-danger-soft)', color: 'var(--color-danger)', border: '1px solid var(--color-danger-soft)' },
  kpiSection: { display: 'grid', gridTemplateColumns: 'repeat(4, minmax(0, 1fr))', gap: 'var(--spacing-4)' },
  skeletonCard: { minHeight: '120px', borderRadius: 'var(--radius-lg)', background: 'var(--color-surface-muted)' },
  empty: { minHeight: '150px', display: 'grid', placeItems: 'center', color: 'var(--color-text-secondary)', borderRadius: 'var(--radius-lg)', background: 'var(--color-surface-alt)' },
  responsiveChart: { width: '100%', minWidth: 0, height: '250px', paddingTop: '0.5rem' },
  doughnutChart: { width: '100%', minWidth: 0, display: 'grid', gap: '0.25rem', justifyItems: 'stretch' },
  doughnutLegend: { display: 'flex', flexWrap: 'wrap', justifyContent: 'center', gap: '0.7rem 1rem', padding: '0 0.25rem' },
  legendItem: { display: 'inline-flex', alignItems: 'center', gap: '0.35rem', color: 'var(--color-text-secondary)', fontSize: '0.7rem', whiteSpace: 'nowrap' },
  legendDot: { width: '0.5rem', height: '0.5rem', borderRadius: '50%', flex: '0 0 auto' },
  tooltip: { display: 'grid', gap: '0.25rem', padding: '0.65rem 0.8rem', borderRadius: '0.6rem', background: 'var(--color-surface)', color: 'var(--color-text-primary)', boxShadow: '0 8px 20px rgba(15, 42, 42, 0.18)', fontSize: '0.75rem', border: '1px solid var(--color-border)' },
  insightList: { display: 'grid', gap: 'var(--spacing-3)' },
  insightItem: { display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'center', gap: 'var(--spacing-1) var(--spacing-3)', minWidth: 0, background: 'var(--color-surface-alt)', borderRadius: 'var(--radius-md)', padding: '0.8rem 0.9rem', border: '1px solid var(--color-border)' },
  insightLabel: { color: 'var(--color-text-secondary)', fontSize: 'var(--font-size-sm)', fontWeight: 600 },
  insightValue: { color: 'var(--color-text-primary)', fontSize: 'var(--font-size-md)', fontWeight: 700, minWidth: 0, maxWidth: '100%', textAlign: 'right', overflowWrap: 'anywhere', marginLeft: 'auto' },
  mobileTopRow: { display: 'grid', gap: 'var(--spacing-4)' },
  mobileGrid: { gridTemplateColumns: '1fr', gridTemplateRows: 'auto', gap: 'var(--spacing-3)' },
};
