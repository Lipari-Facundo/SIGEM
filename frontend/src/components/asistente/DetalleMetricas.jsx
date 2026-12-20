import { describirMetricas, textoCalculadoEn } from './metricasUsadas';

/** Detalle desplegable de dónde salen los datos de una respuesta (HU-04). */
export default function DetalleMetricas({ respuesta }) {
  const metricas = describirMetricas(respuesta?.metricasUsadas);
  if (metricas.length === 0) return null;
  return (
    <details className="asistente-detalle">
      <summary>De dónde salen los datos ({metricas.length} {metricas.length === 1 ? 'métrica' : 'métricas'})</summary>
      <ul>
        {metricas.map((m, i) => (
          <li key={i}>
            <strong>{m.nombre}</strong>
            <span>Agrupado por: {m.agrupado}</span>
            <span>Filtros: {m.filtros}</span>
            <span>Período: {m.periodo}</span>
          </li>
        ))}
      </ul>
      {respuesta.calculadoEn && <p>Calculado el {textoCalculadoEn(respuesta.calculadoEn)}.</p>}
    </details>
  );
}
