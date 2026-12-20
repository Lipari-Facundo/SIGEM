import { useEffect, useRef, useState } from 'react';
import Button from '../ui/Button';
import Icono from '../ui/Icono';
import useConfirm from '../../hooks/useConfirm';
import { tableroService } from '../../services/api';
import DetalleMetricas from './DetalleMetricas';
import MensajeInforme from './MensajeInforme';
import TextoIa from './TextoIa';
import { MAX_LARGO, nuevoId, pedidoDesdeConversacion } from './conversacion';
import './AsistenteIa.css';

// HU-08: solo usan métricas del catálogo (CatalogoMetricasIa).
const SUGERENCIAS = [
  '¿Cuántos insumos del depósito están bajo mínimo o sin stock?',
  'Armá un informe de incidentes por prioridad y estado',
  '¿Cómo evolucionaron los incidentes de prioridad alta por semana?',
  '¿En qué estado está la flota de móviles hoy?',
  'Informe de equipos médicos por tipo y estado',
];

// Para seguir consultando después de cada respuesta (también solo métricas del catálogo).
const MAS_SUGERENCIAS = [
  '¿Qué móviles atendieron más incidentes en el período?',
  '¿Cuáles fueron los insumos más consumidos en los últimos 30 días?',
  '¿Quién hizo más horas de guardia en el período?',
  'Informe de pedidos de reposición por estado, móviles e internos',
  '¿Qué categorías de insumos se consumieron más en el período?',
  '¿Cuántos incidentes hubo por día en el período?',
  '¿Qué días de la semana y franjas horarias tienen más incidentes?',
  '¿Cuántas guardias excedieron el turno o se cerraron solas?',
  '¿Qué insumos tienen menos stock en el depósito?',
  '¿Cuántos controles de móvil dieron con novedades y qué móviles tuvieron más faltantes?',
  '¿Cuántos mantenimientos preventivos y correctivos se hicieron?',
  '¿Cuál es el tiempo de respuesta promedio por prioridad?',
  '¿Qué porcentaje de lo pedido en las reposiciones se entregó?',
  '¿A qué móviles les faltan más insumos frente al stock estándar?',
  '¿Cuál es el kilometraje y la antigüedad de cada móvil?',
];
const CANTIDAD_SEGUIR = 3;

/** Las sugerencias que todavía no se preguntaron, para ofrecer debajo de la última respuesta. */
const sugerenciasParaSeguir = (mensajes) => {
  const hechas = new Set(mensajes.filter((m) => m.rol === 'usuario').map((m) => m.contenido));
  return [...MAS_SUGERENCIAS, ...SUGERENCIAS].filter((s) => !hechas.has(s)).slice(0, CANTIDAD_SEGUIR);
};

/**
 * Asistente IA del Tablero gerencial (solo DIR). La conversación vive solo en el estado de este
 * componente: al cerrarlo, salir del Tablero o recargar, se pierde. El servidor no guarda nada.
 */
export default function AsistenteIa({ desde, hasta, iaHabilitada, onCerrar }) {
  const [mensajes, setMensajes] = useState([]);
  const [texto, setTexto] = useState('');
  const [generando, setGenerando] = useState(false);
  const pedidoEnCurso = useRef(null);
  const finRef = useRef(null);
  const campoRef = useRef(null);

  const deshabilitado = iaHabilitada === false;

  // Al cerrar el panel se cancela el pedido que esté en curso.
  useEffect(() => () => pedidoEnCurso.current?.abort(), []);

  useEffect(() => {
    finRef.current?.scrollIntoView({ block: 'end' });
  }, [mensajes, generando]);

  useEffect(() => {
    if (!deshabilitado) campoRef.current?.focus();
  }, [deshabilitado]);

  const confirmar = useConfirm();
  const confirmando = useRef(false);

  // Cerrar borra la conversación: si hay mensajes, se avisa antes (los informes se descargan antes de cerrar).
  const cerrar = async () => {
    if (confirmando.current) return;
    if (mensajes.length > 0) {
      confirmando.current = true;
      const seguir = await confirmar({
        titulo: 'Cerrar el asistente',
        mensaje: 'Se va a borrar la conversación y los informes que no descargaste. Al volver a abrirlo empieza una consulta nueva.',
        textoConfirmar: 'Cerrar y borrar',
        tono: 'danger',
      });
      confirmando.current = false;
      if (!seguir) return;
    }
    onCerrar();
  };

  useEffect(() => {
    const alPresionar = (e) => {
      if (e.key === 'Escape') cerrar();
    };
    document.addEventListener('keydown', alPresionar);
    return () => document.removeEventListener('keydown', alPresionar);
  });

  const enviar = (contenido) => {
    const pregunta = contenido.trim();
    if (!pregunta || generando || deshabilitado) return;
    setTexto('');
    pedir([...mensajes, { id: nuevoId(), rol: 'usuario', contenido: pregunta }]);
  };

  // Tras un error se vuelve a mandar la última pregunta (sin el aviso de error).
  const reintentar = () => {
    if (generando || deshabilitado) return;
    const sinErrores = mensajes.filter((m) => !m.error);
    if (sinErrores[sinErrores.length - 1]?.rol === 'usuario') pedir(sinErrores);
  };

  const pedir = (conPregunta) => {
    setMensajes(conPregunta);
    setGenerando(true);

    const controlador = new AbortController();
    pedidoEnCurso.current = controlador;
    tableroService.chatIa(pedidoDesdeConversacion(conPregunta, desde, hasta), { signal: controlador.signal })
      .then((res) => {
        setMensajes((actuales) => [...actuales, { id: nuevoId(), rol: 'asistente', respuesta: res.data }]);
      })
      .catch((e) => {
        if (controlador.signal.aborted) return;
        const mensaje = e.response?.data?.message
          || (e.response ? 'No se pudo obtener la respuesta del asistente.'
            : e.code === 'ECONNABORTED' ? 'La IA tardó demasiado en responder. Probá de nuevo o con una pregunta más concreta.'
              : 'No hay conexión con el servidor. Revisá tu conexión y reintentá.');
        setMensajes((actuales) => [...actuales, { id: nuevoId(), rol: 'asistente', error: true, contenido: mensaje }]);
      })
      .finally(() => {
        if (!controlador.signal.aborted) setGenerando(false);
      });
  };

  const alEscribir = (e) => {
    if (e.key === 'Enter' && !e.shiftKey) {
      e.preventDefault();
      enviar(texto);
    }
  };

  return (
    <aside className="asistente-ia" role="dialog" aria-modal="false" aria-labelledby="asistente-ia-titulo">
      <header className="asistente-ia__encabezado">
        <div>
          <h2 id="asistente-ia-titulo"><Icono nombre="chispa" tamano={18} /> Asistente IA</h2>
          <p>Preguntá por incidentes, flota, equipos médicos, insumos o reposiciones. La conversación no se guarda.</p>
        </div>
        <Button variant="ghost" size="sm" onClick={cerrar} aria-label="Cerrar el asistente">
          <Icono nombre="cerrar" tamano={18} /> Cerrar
        </Button>
      </header>

      <div className="asistente-ia__mensajes" aria-live="polite">
        {deshabilitado && (
          <p className="asistente-ia__aviso" role="status">
            La IA no está configurada en este servidor. El resto del Tablero funciona normalmente.
          </p>
        )}
        {mensajes.length === 0 && !deshabilitado && (
          <div className="asistente-ia__sugerencias">
            <p>Probá con alguna de estas preguntas:</p>
            <ul>
              {SUGERENCIAS.map((sugerencia) => (
                <li key={sugerencia}>
                  <button type="button" onClick={() => enviar(sugerencia)} disabled={generando}>{sugerencia}</button>
                </li>
              ))}
            </ul>
          </div>
        )}
        {mensajes.map((m) => (
          <div key={m.id} className={`asistente-ia__mensaje asistente-ia__mensaje--${m.rol}${m.respuesta?.tipo === 'informe' ? ' asistente-ia__mensaje--informe' : ''}${m.error ? ' asistente-ia__mensaje--error' : ''}`}>
            {m.rol === 'usuario' && <p className="asistente-ia__texto">{m.contenido}</p>}
            {m.rol === 'asistente' && m.error && (
              <div role="alert">
                <p className="asistente-ia__texto">{m.contenido}</p>
                {m.id === mensajes[mensajes.length - 1]?.id && (
                  <Button variant="ghost" size="sm" onClick={reintentar} disabled={generando}>Reintentar</Button>
                )}
              </div>
            )}
            {m.rol === 'asistente' && !m.error && m.respuesta?.tipo === 'informe' && <MensajeInforme respuesta={m.respuesta} />}
            {m.rol === 'asistente' && !m.error && m.respuesta?.tipo !== 'informe' && <TextoIa texto={m.respuesta?.mensaje} />}
            {m.rol === 'asistente' && !m.error && <DetalleMetricas respuesta={m.respuesta} />}
          </div>
        ))}
        {!generando && !deshabilitado && mensajes.length > 0 && mensajes[mensajes.length - 1].rol === 'asistente'
          && !mensajes[mensajes.length - 1].error && (
          <div className="asistente-ia__sugerencias asistente-ia__sugerencias--seguir">
            <p>Seguí consultando:</p>
            <ul>
              {sugerenciasParaSeguir(mensajes).map((sugerencia) => (
                <li key={sugerencia}>
                  <button type="button" onClick={() => enviar(sugerencia)}>{sugerencia}</button>
                </li>
              ))}
            </ul>
          </div>
        )}
        {generando && (
          <div className="asistente-ia__mensaje asistente-ia__mensaje--asistente asistente-ia__generando" role="status">
            <span className="asistente-ia__puntos" aria-hidden="true"><span /><span /><span /></span>
            Generando respuesta…
          </div>
        )}
        <div ref={finRef} />
      </div>

      <form className="asistente-ia__entrada" onSubmit={(e) => { e.preventDefault(); enviar(texto); }}>
        <label htmlFor="asistente-ia-campo" className="sr-only">Tu pregunta</label>
        <textarea
          id="asistente-ia-campo"
          ref={campoRef}
          rows={2}
          maxLength={MAX_LARGO}
          value={texto}
          onChange={(e) => setTexto(e.target.value)}
          onKeyDown={alEscribir}
          placeholder={deshabilitado ? 'Asistente no disponible' : 'Escribí tu pregunta (Enter envía, Shift+Enter hace salto de línea)'}
          disabled={deshabilitado}
        />
        <Button type="submit" disabled={deshabilitado || generando || !texto.trim()}>Enviar</Button>
      </form>
    </aside>
  );
}
