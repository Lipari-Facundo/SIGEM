/** Botón de solo ícono. `label` es obligatorio: es lo que lee el lector de pantalla. */
export default function IconButton({ label, className = '', children, ...props }) {
  return (
    <button type="button" className={`ui-icon-btn ${className}`.trim()} aria-label={label} title={label} {...props}>
      {children}
    </button>
  );
}
