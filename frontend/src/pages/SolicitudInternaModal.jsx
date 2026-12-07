import { useEffect, useState } from 'react';
import Button from '../components/ui/Button';
import { reposicionInternaService } from '../services/api';
import { comoLista } from '../utils/listas';
import { formatearFechaHora } from '../utils/fechas';

export const ESTADOS_REABASTECIBLES = ['PENDIENTE', 'EN_PROCESO', 'PARCIAL'];

// Catálogos de presentación compartidos con el historial (RegistrarReposicionEnfermeria):
// replican los enums EstadoReposicion y la prioridad del backend; no son datos.
export const ESTADO_BADGE_CLASSES = {
  PENDIENTE: 'is-pending',
  EN_PROCESO: 'is-processing',
  PARCIAL: 'is-pending',
  APROBADA: 'is-completed',
  COMPLETADA: 'is-completed',
  ENTREGADA: 'is-completed',
  RECHAZADA: 'is-rejected',
  CANCELADA: 'is-neutral',
};
export const PRIORIDAD_BADGE_CLASSES = {
  URGENTE: 'is-urgent',
  NORMAL: 'is-normal',
  PROGRAMADA: 'is-scheduled',
};
export const etiquetaEnum = (valor) => {
  if (!valor) return '—';
  const texto = String(valor).replaceAll('_', ' ').toLowerCase();
  return texto.charAt(0).toUpperCase() + texto.slice(1);
};

/** Resumen de los ítems para la fila del historial: "3 insumos · 25 u." */
export function resumenItems(items) {
  const lista = Array.isArray(items) ? items : [];
  const unidades = lista.reduce((total, item) => total + (Number(item.cantidadSolicitada) || 0), 0);
  return {
    cantidad: lista.length,
    unidades,
    primero: lista[0] ? (lista[0].insumoNombre || `Insumo #${lista[0].insumoId}`) : '',
  };
}

const pendienteDe = (item) => Math.max(0, (item.cantidadSolicitada || 0) - (item.cantidadEntregada || 0));

/**
 * Detalle de una solicitud interna y, en modo "reabastecer", carga de lo recibido para
 * sumarlo al stock del depósito central.
 */
export default function SolicitudInternaModal({ solicitudId, modo, onClose, onReabastecida }) {
  const [solicitud, setSolicitud] = useState(null);
  const [cantidades, setCantidades] = useState({});
  const [observaciones, setObservaciones] = useState('');
  const [cargando, setCargando] = useState(true);
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState('');
  const [erroresCampo, setErroresCampo] = useState({});

  useEffect(() => {
    let activo = true;
    reposicionInternaService.detalle(solicitudId)
      .then(({ data }) => {
        if (!activo) return;
        setSolicitud(data);
        const iniciales = {};
        comoLista(data?.items).forEach((item) => { iniciales[item.id] = String(pendienteDe(item)); });
        setCantidades(iniciales);
      })
      .catch((exception) => {
        if (activo) setError(exception.response?.data?.message || 'No se pudo cargar la solicitud.');
      })
      .finally(() => { if (activo) setCargando(false); });
    return () => { activo = false; };
  }, [solicitudId]);

  const items = comoLista(solicitud?.items);
  const reabastecer = modo === 'reabastecer' && ESTADOS_REABASTECIBLES.includes(solicitud?.estado);
  // Recibido/Falta solo aportan si hubo reabastecimiento (o se está cargando uno).
  const hayRecepcion = reabastecer || items.some((item) => (Number(item.cantidadEntregada) || 0) > 0);
  const columnas = 2 + (hayRecepcion ? 2 : 0) + (reabastecer ? 1 : 0);
  const totalSolicitado = items.reduce((total, item) => total + (Number(item.cantidadSolicitada) || 0), 0);
  const totalRecibido = items.reduce((total, item) => total + (Number(item.cantidadEntregada) || 0), 0);

  const validar = () => {
    const errores = {};
    let total = 0;
    items.forEach((item) => {
      const texto = cantidades[item.id] ?? '';
      if (texto === '') return;
      const valor = Number(texto);
      if (!Number.isInteger(valor) || valor < 0) {
        errores[item.id] = 'Ingresá un número entero, 0 o más.';
      } else if (valor > pendienteDe(item)) {
        errores[item.id] = `Máximo ${pendienteDe(item)} (lo que falta recibir).`;
      } else {
        total += valor;
      }
    });
    setErroresCampo(errores);
    if (Object.keys(errores).length) return false;
    if (total === 0) {
      setError('Ingresá la cantidad recibida de al menos un insumo.');
      return false;
    }
    return true;
  };

  const confirmar = async (event) => {
    event.preventDefault();
    setError('');
    if (!validar()) return;
    setGuardando(true);
    try {
      const { data } = await reposicionInternaService.reabastecer(solicitudId, {
        observaciones: observaciones.trim() || null,
        items: items
          .filter((item) => Number(cantidades[item.id] || 0) > 0)
          .map((item) => ({ itemId: item.id, cantidad: Number(cantidades[item.id]) })),
      });
      onReabastecida(data);
    } catch (exception) {
      setError(exception.response?.data?.message || 'No se pudo registrar el reabastecimiento.');
    } finally {
      setGuardando(false);
    }
  };

  return (
    <div className="internal-requisition-modal-backdrop" role="presentation">
      <section className="internal-requisition-modal" role="dialog" aria-modal="true" aria-labelledby="internal-detail-title">
        <header className="internal-requisition-modal-header">
          <div>
            <h2 id="internal-detail-title">
              {reabastecer ? 'Reabastecer' : 'Detalle de la'} solicitud #{solicitudId}
            </h2>
            {solicitud && (
              <div className="internal-requisition-detail-meta">
                <span className={`internal-requisition-badge ${ESTADO_BADGE_CLASSES[solicitud.estado] || 'is-neutral'}`}>
                  {etiquetaEnum(solicitud.estado)}
                </span>
                <span className={`internal-requisition-badge ${PRIORIDAD_BADGE_CLASSES[solicitud.prioridad] || 'is-neutral'}`}>
                  {etiquetaEnum(solicitud.prioridad)}
                </span>
                {solicitud.archivado && <span className="internal-requisition-badge is-neutral">Archivado</span>}
                <span>{formatearFechaHora(solicitud.fechaEmision || solicitud.fecha)} · {solicitud.solicitanteNombre || solicitud.enfermeroNombre || '—'}</span>
              </div>
            )}
          </div>
          <button type="button" className="internal-requisition-modal-close" onClick={onClose} aria-label="Cerrar">×</button>
        </header>

        {error && <div className="internal-requisition-alert is-error" role="alert">{error}</div>}
        {cargando && <p>Cargando solicitud…</p>}

        {!cargando && solicitud && (
          <form onSubmit={confirmar} noValidate>
            {reabastecer && (
              <p className="internal-requisition-help">
                Cargá lo que llegó de cada insumo. Se suma al stock del depósito central y queda registrado como ingreso.
              </p>
            )}
            {modo === 'reabastecer' && !reabastecer && (
              <div className="internal-requisition-alert is-error" role="alert">
                Esta solicitud está {solicitud.estado}: ya no se puede reabastecer.
              </div>
            )}
            <div className="internal-requisition-table-wrap">
              <table className="internal-requisition-table">
                <thead>
                  <tr>
                    <th>Insumo</th>
                    <th>Solicitado</th>
                    {hayRecepcion && <th>Recibido</th>}
                    {hayRecepcion && <th>Falta</th>}
                    {reabastecer && <th>Recibido ahora</th>}
                  </tr>
                </thead>
                <tbody>
                  {items.map((item) => (
                    <tr key={item.id}>
                      <td>{item.insumoNombre || `Insumo #${item.insumoId}`}</td>
                      <td>{item.cantidadSolicitada ?? 0}</td>
                      {hayRecepcion && <td>{item.cantidadEntregada ?? 0}</td>}
                      {hayRecepcion && <td>{pendienteDe(item)}</td>}
                      {reabastecer && (
                        <td>
                          <input
                            type="number"
                            min="0"
                            max={pendienteDe(item)}
                            step="1"
                            disabled={pendienteDe(item) === 0}
                            value={cantidades[item.id] ?? ''}
                            aria-invalid={Boolean(erroresCampo[item.id])}
                            aria-label={`Cantidad recibida de ${item.insumoNombre || item.insumoId}`}
                            onChange={(event) => setCantidades((actuales) => ({ ...actuales, [item.id]: event.target.value }))}
                          />
                          {erroresCampo[item.id] && <small className="internal-requisition-field-error">{erroresCampo[item.id]}</small>}
                        </td>
                      )}
                    </tr>
                  ))}
                  {items.length === 0 && (
                    <tr><td colSpan={columnas}>La solicitud no tiene insumos.</td></tr>
                  )}
                </tbody>
                {items.length > 0 && (
                  <tfoot>
                    <tr>
                      <td><strong>Total</strong></td>
                      <td><strong>{totalSolicitado} u.</strong></td>
                      {hayRecepcion && <td><strong>{totalRecibido} u.</strong></td>}
                      {hayRecepcion && <td><strong>{totalSolicitado - totalRecibido} u.</strong></td>}
                      {reabastecer && <td />}
                    </tr>
                  </tfoot>
                )}
              </table>
            </div>

            {(solicitud.observaciones || solicitud.motivoResolucion || solicitud.usuarioUltimaGestion) && (
              <dl className="internal-requisition-detail-gestion">
                {solicitud.observaciones && (<><dt>Observaciones</dt><dd>{solicitud.observaciones}</dd></>)}
                {solicitud.motivoResolucion && (<><dt>Motivo de resolución</dt><dd>{solicitud.motivoResolucion}</dd></>)}
                {solicitud.usuarioUltimaGestion && (
                  <><dt>Última gestión</dt><dd>{solicitud.usuarioUltimaGestion}{solicitud.fechaUltimaGestion ? ` · ${formatearFechaHora(solicitud.fechaUltimaGestion)}` : ''}</dd></>
                )}
              </dl>
            )}

            {reabastecer && (
              <label className="internal-requisition-field">
                <span>Observaciones de la recepción (opcional)</span>
                <textarea
                  rows="2"
                  maxLength={500}
                  value={observaciones}
                  onChange={(event) => setObservaciones(event.target.value)}
                />
              </label>
            )}

            <footer className="internal-requisition-modal-actions">
              <Button type="button" disabled={guardando} onClick={onClose}>
                {reabastecer ? 'Cancelar' : 'Cerrar'}
              </Button>
              {reabastecer && (
                <Button type="submit" disabled={guardando}>
                  {guardando ? 'Registrando…' : 'Confirmar ingreso al depósito'}
                </Button>
              )}
            </footer>
          </form>
        )}
      </section>
    </div>
  );
}
