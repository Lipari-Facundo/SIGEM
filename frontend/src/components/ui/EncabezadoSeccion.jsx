/**
 * Encabezado común de las secciones: banda verde redondeada con antetítulo, título, descripción
 * y acciones a la derecha. Las acciones van con <Button>: sobre el verde se ven claras.
 */
export default function EncabezadoSeccion({ antetitulo, titulo, descripcion, acciones, children, className = '', fijo = true }) {
  const clases = ['encabezado-seccion', fijo ? 'sigem-sticky-top' : '', className].filter(Boolean).join(' ');
  return (
    <header className={clases}>
      <div className="encabezado-seccion__textos">
        {antetitulo && <p className="encabezado-seccion__antetitulo">{antetitulo}</p>}
        <h1>{titulo}</h1>
        {descripcion && <p className="encabezado-seccion__descripcion">{descripcion}</p>}
        {children}
      </div>
      {acciones && <div className="encabezado-seccion__acciones">{acciones}</div>}
    </header>
  );
}
