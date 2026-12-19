import { bloquesDeTexto } from '../../utils/textoIa';

/** Texto escrito por la IA: títulos, viñetas y párrafos como texto plano (nunca HTML). */
export default function TextoIa({ texto }) {
  return (
    <div className="asistente-ia__texto">
      {bloquesDeTexto(texto).map((bloque, i) => {
        if (bloque.tipo === 'titulo') return <p key={i}><strong>{bloque.texto}</strong></p>;
        if (bloque.tipo === 'lista') return <ul key={i}>{bloque.items.map((item, j) => <li key={j}>{item}</li>)}</ul>;
        return <p key={i}>{bloque.texto}</p>;
      })}
    </div>
  );
}
