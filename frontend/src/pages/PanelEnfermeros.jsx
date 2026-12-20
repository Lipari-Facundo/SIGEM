import { useCallback, useEffect, useMemo, useState } from 'react';
import Sidebar from '../components/Sidebar';
import KpiCard from '../components/ui/KpiCard';
import { guardiaService } from '../services/api';
import { formatearFechaHora, formatearHora } from '../utils/fechas';
import { comoLista } from '../utils/listas';
import './PanelEnfermeros.css';
import EncabezadoSeccion from '../components/ui/EncabezadoSeccion';
import Button from '../components/ui/Button';
import Modal from '../components/ui/Modal';
import useEnVivo from '../hooks/useEnVivo';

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

const estadoDe = (fila) => (!fila.activo ? 'Inactivo' : fila.guardia ? 'En guardia' : 'Sin guardia');

const tieneUrgencia = (fila) => fila.incidentesActivos.some((incidente) => incidente.prioridad === 'ALTA');

/** Panel del coordinador: actividad de los enfermeros, su móvil y si tienen una urgencia asignada. */
export default function PanelEnfermeros() {
  const [filas, setFilas] = useState([]);
  const [cargando, setCargando] = useState(true);
  const [error, setError] = useState('');
  const [filtro, setFiltro] = useState('todos');
  const [busqueda, setBusqueda] = useState('');
  const [actualizado, setActualizado] = useState(null);
  // Se guarda el id: al refrescar cada minuto, el detalle abierto muestra los datos nuevos
  const [detalleId, setDetalleId] = useState(null);
  const detalle = detalleId == null ? null : filas.find((fila) => fila.id === detalleId) || null;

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
  // Tiempo real: recarga cuando otro rol cambia estos datos, sin refrescar la página.
  useEnVivo(['guardias', 'incidentes', 'inventario', 'controles'], () => { cargar(); });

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
                  <div className="panel-enf-card__datos">
                    <strong>{fila.nombre}</strong>
                    <span className={`panel-enf-estado${fila.guardia ? ' is-guardia' : !fila.activo ? ' is-inactivo' : ''}`}>
                      {estadoDe(fila)}
                    </span>
                  </div>
                  <Button variant="secondary" size="sm" onClick={() => setDetalleId(fila.id)}
                    aria-label={`Ver detalle de ${fila.nombre}`}>
                    Ver detalle
                  </Button>
                </article>
              );
            })}
          </section>
        )}

        {detalle && (
          <Modal open sinMarco onClose={() => setDetalleId(null)} cerrarAlClickFuera
            panelClassName="panel-enf-modal" etiquetadoPor="panel-enf-detalle-titulo">
            <header className="panel-enf-modal__encabezado">
              <div>
                <h2 id="panel-enf-detalle-titulo">{detalle.nombre}</h2>
                <small>@{detalle.username}</small>
              </div>
              <span className={`panel-enf-estado${detalle.guardia ? ' is-guardia' : !detalle.activo ? ' is-inactivo' : ''}`}>
                {estadoDe(detalle)}
              </span>
            </header>

            {detalle.guardia ? (
              <dl>
                <dt>Móvil</dt><dd>{detalle.guardia.movil || '—'}</dd>
                <dt>Turno</dt><dd>{detalle.guardia.turno || '—'}</dd>
                <dt>Desde</dt><dd>{formatearFechaHora(detalle.guardia.inicio)}</dd>
                <dt>Fin programado</dt><dd>{formatearFechaHora(detalle.guardia.finProgramada)}</dd>
                <dt>Incidente</dt>
                <dd>
                  {detalle.incidentesActivos.length === 0 ? 'Sin incidentes activos' : (
                    <span className="panel-enf-incidentes">
                      {detalle.incidentesActivos.map((incidente) => (
                        <span
                          key={incidente.numero}
                          className={`panel-enf-badge${incidente.prioridad === 'ALTA' ? ' is-urgencia' : ''}`}
                        >
                          #{incidente.numero} · Prioridad {etiqueta(incidente.prioridad).toLowerCase()} · {etiqueta(incidente.estado)}
                        </span>
                      ))}
                    </span>
                  )}
                </dd>
              </dl>
            ) : (
              <p className="panel-enf-sin-guardia">{detalle.activo ? 'No tiene una guardia activa.' : 'Usuario dado de baja.'}</p>
            )}

            {detalle.guardia?.turnoExcedido && (
              <p className="panel-enf-aviso">Turno excedido: la guardia sigue abierta hasta cerrar sus incidentes.</p>
            )}

            <div className="panel-enf-modal__acciones">
              <Button variant="secondary" onClick={() => setDetalleId(null)}>Cerrar</Button>
            </div>
          </Modal>
        )}
      </main>
    </div>
  );
}
