import { useState } from 'react';
import Button from '../ui/Button';
import { useAuth } from '../../context/AuthContext';
import { exportarExcel, exportarPdf } from './exportarInforme';
import { AVISO_INFORME } from './metricasUsadas';
import TextoIa from './TextoIa';

const formatoNumero = new Intl.NumberFormat('es-AR');

/** Las cifras llegan como números; los grupos chicos, como el texto "menos de 3". */
const celda = (valor) => (typeof valor === 'number' ? formatoNumero.format(valor) : String(valor ?? ''));

/** Informe del Asistente IA: título, período, tablas armadas por el backend y análisis. Sin gráficos. */
export default function MensajeInforme({ respuesta }) {
  const { user } = useAuth();
  const emitidoPor = `${`${user?.nombre || ''} ${user?.apellido || ''}`.trim() || user?.username || ''} (${user?.rol || ''})`;
  const [armandoExcel, setArmandoExcel] = useState(false);
  const [errorDescarga, setErrorDescarga] = useState('');

  const descargarExcel = () => {
    setArmandoExcel(true);
    setErrorDescarga('');
    exportarExcel(respuesta, emitidoPor)
      .catch(() => setErrorDescarga('No se pudo armar el Excel. Probá de nuevo.'))
      .finally(() => setArmandoExcel(false));
  };

  return (
    <article className="asistente-informe" aria-label={`Informe: ${respuesta.titulo}`}>
      <header>
        <span className="asistente-informe__marca">Generado con IA</span>
        <h3>{respuesta.titulo}</h3>
        {respuesta.periodo && <p className="asistente-informe__periodo">Período: {respuesta.periodo}</p>}
        <div className="asistente-informe__acciones">
          <Button variant="secondary" size="sm" onClick={() => exportarPdf(respuesta, emitidoPor)}>PDF</Button>
          <Button variant="secondary" size="sm" onClick={descargarExcel} disabled={armandoExcel}>
            {armandoExcel ? 'Armando Excel…' : 'Excel'}
          </Button>
        </div>
        {errorDescarga && <p className="asistente-informe__error" role="alert">{errorDescarga}</p>}
      </header>

      {(respuesta.secciones || []).map((seccion, i) => (
        <section key={i} className="asistente-informe__seccion">
          <h4>{seccion.titulo}</h4>
          <div className="asistente-informe__tabla">
            <table>
              <thead>
                <tr>{seccion.columnas.map((columna, c) => <th key={c} scope="col">{columna}</th>)}</tr>
              </thead>
              <tbody>
                {seccion.filas.length === 0 && (
                  <tr><td colSpan={seccion.columnas.length}>Sin datos en el período.</td></tr>
                )}
                {seccion.filas.map((fila, f) => (
                  <tr key={f}>{fila.map((valor, c) => (c === 0
                    ? <th key={c} scope="row">{celda(valor)}</th>
                    : <td key={c}>{celda(valor)}</td>))}</tr>
                ))}
              </tbody>
              {seccion.totales && (
                <tfoot>
                  <tr>{seccion.totales.map((valor, c) => (c === 0
                    ? <th key={c} scope="row">{celda(valor)}</th>
                    : <td key={c}>{celda(valor)}</td>))}</tr>
                </tfoot>
              )}
            </table>
          </div>
        </section>
      ))}

      {respuesta.analisis && (
        <section className="asistente-informe__analisis">
          <h4>Análisis</h4>
          <TextoIa texto={respuesta.analisis} />
        </section>
      )}
      <p className="asistente-informe__aviso">{AVISO_INFORME}</p>
    </article>
  );
}
