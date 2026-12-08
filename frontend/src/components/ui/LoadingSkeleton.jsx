/** Barras de carga mientras llegan los datos. */
export default function LoadingSkeleton({ rows = 3, height = '1rem', className = '', label = 'Cargando…', ...props }) {
  return (
    <div className={`ui-skeleton ${className}`.trim()} role="status" aria-label={label} {...props}>
      {Array.from({ length: rows }).map((_, index) => (
        <div key={index} className="ui-skeleton__bar" style={{ height }} />
      ))}
    </div>
  );
}
