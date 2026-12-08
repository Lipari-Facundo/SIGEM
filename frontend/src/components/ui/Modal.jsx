import { useEffect, useId, useRef } from 'react';
import { createPortal } from 'react-dom';
import IconButton from './IconButton';

const ENFOCABLES = 'a[href], button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/**
 * Modal accesible: se cierra con Escape (y con clic afuera si `cerrarAlClickFuera`),
 * mantiene el foco adentro y lo devuelve al elemento que lo abrió.
 * size: sm | md | lg. En móvil se muestra como hoja inferior.
 *
 * `sinMarco`: para modales que ya tienen su propio diseño. Solo aporta overlay, rol de
 * diálogo, Escape y manejo del foco; el contenido y el panel (`panelClassName`/`panelStyle`)
 * los define la pantalla. `etiqueta` nombra el diálogo para lectores de pantalla.
 */
export default function Modal({
  open,
  onClose,
  title,
  size = 'md',
  footer,
  cerrarAlClickFuera = false,
  className = '',
  sinMarco = false,
  panelClassName = '',
  panelStyle,
  etiqueta,
  etiquetadoPor,
  children,
}) {
  const panelRef = useRef(null);
  const tituloId = useId();
  const onCloseRef = useRef(onClose);
  useEffect(() => { onCloseRef.current = onClose; }, [onClose]);

  useEffect(() => {
    if (!open) return undefined;
    const previo = document.activeElement;
    const panel = panelRef.current;
    const primero = panel?.querySelector('[autofocus]') || panel?.querySelector(ENFOCABLES) || panel;
    primero?.focus();
    const overflowPrevio = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const alTeclear = (e) => {
      if (e.key === 'Escape') {
        e.stopPropagation();
        onCloseRef.current?.();
        return;
      }
      if (e.key !== 'Tab' || !panel) return;
      const nodos = [...panel.querySelectorAll(ENFOCABLES)];
      if (nodos.length === 0) { e.preventDefault(); return; }
      const [inicio, fin] = [nodos[0], nodos[nodos.length - 1]];
      if (e.shiftKey && document.activeElement === inicio) { e.preventDefault(); fin.focus(); }
      else if (!e.shiftKey && document.activeElement === fin) { e.preventDefault(); inicio.focus(); }
    };
    document.addEventListener('keydown', alTeclear);
    return () => {
      document.removeEventListener('keydown', alTeclear);
      document.body.style.overflow = overflowPrevio;
      if (previo instanceof HTMLElement) previo.focus();
    };
  }, [open]);

  if (!open) return null;

  if (sinMarco) {
    return createPortal(
      <div
        className={`ui-modal-overlay ${className}`.trim()}
        onMouseDown={(e) => { if (cerrarAlClickFuera && e.target === e.currentTarget) onClose?.(); }}
      >
        <div
          ref={panelRef}
          role="dialog"
          aria-modal="true"
          aria-label={etiquetadoPor ? undefined : etiqueta}
          aria-labelledby={etiquetadoPor}
          tabIndex={-1}
          className={`ui-modal-panel ${panelClassName}`.trim()}
          style={panelStyle}
        >
          {children}
        </div>
      </div>,
      document.body,
    );
  }

  return createPortal(
    <div
      className="ui-modal-overlay"
      onMouseDown={(e) => { if (cerrarAlClickFuera && e.target === e.currentTarget) onClose?.(); }}
    >
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={title ? tituloId : undefined}
        tabIndex={-1}
        className={`ui-modal ${size !== 'md' ? `ui-modal--${size}` : ''} ${className}`.trim()}
      >
        {(title || onClose) && (
          <div className="ui-modal__header">
            {title && <h2 id={tituloId} className="ui-modal__title">{title}</h2>}
            {onClose && (
              <IconButton label="Cerrar" onClick={onClose}>
                <span aria-hidden="true" style={{ fontSize: '1.4rem', lineHeight: 1 }}>×</span>
              </IconButton>
            )}
          </div>
        )}
        <div className="ui-modal__body">{children}</div>
        {footer && <div className="ui-modal__footer">{footer}</div>}
      </div>
    </div>,
    document.body,
  );
}
