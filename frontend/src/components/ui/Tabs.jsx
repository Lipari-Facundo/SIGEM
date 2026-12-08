import './Tabs.css';

/**
 * Pestañas accesibles con estilos por clase CSS (no inline): así la pestaña que deja de estar
 * activa pierde el subrayado. Mezclar `borderBottom` con `borderBottomColor` inline dejaba
 * marcadas dos pestañas a la vez.
 *
 * items: [{ id, label, badge? }]
 */
export default function Tabs({ items, value, onChange, ariaLabel, variant = 'underline', className = '' }) {
  return (
    <div role="tablist" aria-label={ariaLabel} className={`sigem-tabs sigem-tabs--${variant} ${className}`.trim()}>
      {items.map((item) => {
        const activa = item.id === value;
        return (
          <button
            key={item.id}
            type="button"
            role="tab"
            aria-selected={activa}
            tabIndex={activa ? 0 : -1}
            className={`sigem-tab${activa ? ' is-active' : ''}`}
            onClick={() => { if (!activa) onChange(item.id); }}
          >
            {item.label}
            {item.badge !== undefined && item.badge !== null && <span className="sigem-tab__badge">{item.badge}</span>}
          </button>
        );
      })}
    </div>
  );
}
