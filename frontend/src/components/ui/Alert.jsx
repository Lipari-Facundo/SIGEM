import IconButton from './IconButton';

/**
 * Aviso en línea. tone: info | success | warning | danger. Los errores se anuncian
 * con role="alert"; el resto con role="status". Queda visible hasta que se cierra.
 */
export default function Alert({ tone = 'info', title, onClose, className = '', children, ...props }) {
  return (
    <div role={tone === 'danger' ? 'alert' : 'status'} className={`ui-alert ui-alert--${tone} ${className}`.trim()} {...props}>
      <div className="ui-alert__body">
        {title && <strong className="ui-alert__title">{title}</strong>}
        {children}
      </div>
      {onClose && (
        <IconButton label="Cerrar aviso" className="ui-alert__close" onClick={onClose}>
          <span aria-hidden="true">×</span>
        </IconButton>
      )}
    </div>
  );
}
