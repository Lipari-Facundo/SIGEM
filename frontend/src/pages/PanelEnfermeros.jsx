import { useCallback, useEffect, useMemo, useState } from 'react';
import Sidebar from '../components/Sidebar';
import KpiCard from '../components/ui/KpiCard';
import { guardiaService } from '../services/api';
import { formatearFechaHora, formatearHora } from '../utils/fechas';
import { comoLista } from '../utils/listas';
import './PanelEnfermeros.css';
import EncabezadoSeccion from '../components/ui/EncabezadoSeccion';
import Button from '../components/ui/Button';

/** Cada cuánto se refresca el panel (ms). */
const REFRESCO_MS = 60000;

const FILTROS = [
  { id: 'todos', label: 'Todos' },
  { id: 'guardia', label: 'En guardia' },
  { id: 'urgencia', label: 'Con urgencia' },
  { id: 'libres', label: 'Sin guardia' },
  { id: 'inactivos', label: 'Inactivos' },
];

const etiqueta = (valor) => {
  if (!valor) return '—';
  const texto = String(valor).replaceAll('_', ' ').toLowerCase();
  return texto.charAt(0).toUpperCase() + texto.slice(1);
};

const tieneUrgencia = (fila) => fila.incidentesActivos.some((incidente) => incidente.prioridad === 'ALTA');

/** Panel del coordinador: actividad de los enfermeros, su móvil y si tienen una urgencia asignada. */
export default function PanelEnfermeros() {
  const [filas, setFilas] = useState([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState('');
  const [filtro, setFiltro] = useState('todos');
  const [busqueda, setBusqueda] = useState('');
  const [actualizado, setActualizado] = useState(null);

  const cargar = useCallback(async () => {
    try {
      const { data } = await guardiaService.panelEnfermeros();
      setFilas(comoLista(data).map((fila) => ({ ...fila, incidentesActivos: comoLista(fila.incidentesActivos) })));
      setActualizado(new Date());
      setError('');
    } catch (e) {
      setError(e?.response?.data?.message || 'No se pudo cargar la actividad de los enfermeros.');
    } finally {
      setCargando(false);
    }
  }, []);

  useEffect(() => {
    cargar();
    const intervalo = setInterval(cargar, REFRESCO_MS);
    return () => clearInterval(intervalo);
  }, [cargar]);

  const resumen = useMemo(() => ({
    enGuardia: filas.filter((fila) => fila.guardia).length,
    libres: filas.filter((fila) => fila.activo && !fila.guardia).length,
    inactivos: filas.filter((fila) => !fila.activo).length,
    urgencias: filas.reduce((total, fila) => total
      + fila.incidentesActivos.filter((incidente) => incidente.prioridad === 'ALTA').length, 0),
  }), [filas]);

  const visibles = useMemo(() => {
    const texto = busqueda.trim().toLocaleLowerCase('es');
    return filas.filter((fila) => {
      const coincideTexto = !texto
        || `${fila.nombre} ${fila.username} ${fila.guardia?.movil || ''}`.toLocaleLowerCase('es').includes(texto);
      const coincideFiltro = filtro === 'todos'
        || (filtro === 'guardia' && fila.guardia)
        || (filtro === 'urgencia' && tieneUrgencia(fila))
        || (filtro === 'libres' && fila.activo && !fila.guardia)
        || (filtro === 'inactivos' && !fila.activo);
      return coincideTexto && coincideFiltro;
    });
  }, [filas, filtro, busqueda]);

  return (
    <div className="panel-enf-page">
      <Sidebar />
      <main className="panel-enf-main">
        <EncabezadoSeccion
          antetitulo="Coordinación"
          titulo="Panel de enfermeros"
          descripcion="Quién está de guardia, en qué móvil y si tiene incidentes o urgencias asignadas."
          acciones={<>
            {actualizado && <small>Actualizado {formatearHora(actualizado)} · se refresca cada minuto</small>}
            <Button variant="secondary" onClick={cargar}>Actualizar</Button>
          </>}
        />

        {error && <div className="panel-enf-error" role="alert">{error}</div>}

        <section className="panel-enf-kpis">
          <KpiCard icon="🩺" label="En guardia" value={resumen.enGuardia} />
          <KpiCard icon="🟢" label="Sin guardia" value={resumen.libres} />
          <KpiCard icon="🚨" label="Urgencias activas" value={resumen.urgencias} />
          <KpiCard icon="⏸" label="Inactivos" value={resumen.inactivos} />
        </section>

        <section className="panel-enf-filtros">
          <div className="panel-enf-chips" role="group" aria-label="Filtrar enfermeros">
            {FILTROS.map((item) => (
              <button
                type="button"
                key={item.id}
                className={filtro === item.id ? 'is-activo' : ''}
                aria-pressed={filtro === item.id}
                onClick={() => setFiltro(item.id)}
              >{item.label}</button>
            ))}
          </div>
          <input
            type="search"
            placeholder="Buscar por nombre, usuario o móvil"
            value={busqueda}
            onChange={(e) => setBusqueda(e.target.value)}
            aria-label="Buscar enfermero"
          />
        </section>

        {cargando ? (
          <p className="panel-enf-vacio">Cargando actividad…</p>
        ) : visibles.length === 0 ? (
          <p className="panel-enf-vacio">No hay enfermeros que coincidan con el filtro.</p>
        ) : (
          <section className="panel-enf-grilla">
            {visibles.map((fila) => {
              const urgencia = tieneUrgencia(fila);
              return (
                <article
                  key={fila.id}
                  className={`panel-enf-card${fila.guardia ? ' is-guardia' : ''}${urgencia ? ' is-urgencia' : ''}${!fila.activo ? ' is-inactivo' : ''}`}
                >
                  <header>
                    <div>
                      <strong>{fila.nombre}</strong>
                      <small>@{fila.username}</small>
                    </div>
                    <span className={`panel-enf-estado${fila.guardia ? ' is-guardia' : !fila.activo ? ' is-inactivo' : ''}`}>
                      {!fila.activo ? 'Inactivo' : fila.guardia ? 'En guardia' : 'Sin guardia'}
                    </span>
                  </header>

                  {fila.guardia ? (
                    <dl>
                      <dt>Móvil</dt><dd>{fila.guardia.movil || '—'}</dd>
                      <dt>Turno</dt><dd>{fila.guardia.turno || '—'}</dd>
                      <dt>Desde</dt><dd>{formatearFechaHora(fila.guardia.inicio)}</dd>
                      <dt>Fin programado</dt><dd>{formatearFechaHora(fila.guardia.finProgramada)}</dd>
                    </dl>
                  ) : (
                    <p className="panel-enf-sin-guardia">{fila.activo ? 'No tiene una guardia activa.' : 'Usuario dado de baja.'}</p>
                  )}

                  {fila.guardia?.turnoExcedido && (
                    <p className="panel-enf-aviso">⏱ Turno excedido: la guardia sigue abierta hasta cerrar sus incidentes.</p>
                  )}

                  <footer>
                    {fila.incidentesActivos.length === 0 ? (
                      <span className="panel-enf-badge">Sin incidentes activos</span>
                    ) : fila.incidentesActivos.map((incidente) => (
                      <span
                        key={incidente.numero}
                        className={`panel-enf-badge${incidente.prioridad === 'ALTA' ? ' is-urgencia' : ''}`}
                        title={`Prioridad ${etiqueta(incidente.prioridad)} · ${etiqueta(incidente.estado)}`}
                      >
                        {incidente.prioridad === 'ALTA' ? 'Urgencia' : 'Incidente'} #{incidente.numero} · {etiqueta(incidente.estado)}
                      </span>
                    ))}
                  </footer>
                </article>
              );
            })}
          </section>
        )}
      </main>
    </div>
  );
}
