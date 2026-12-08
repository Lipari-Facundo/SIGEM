import './Tabs.css';

/**
 * Pestañas accesibles con estilos por clase CSS (no inline): así la pestaña que deja de estar
 * activa pierde el subrayado. Mezclar `borderBottom` con `borderBottomColor` inline dejaba
 * marcadas dos pestañas a la vez.
 *
 * items: [{ id, label, badge? }]
 */
export default function Tabs({ items, value, onChange, ariaLabel, variant = 'underline', className = '' }) {
  // Flechas, Inicio y Fin mueven entre pestañas (patrón WAI-ARIA de tablist).
  const alTeclear = (e) => {
    const indice = items.findIndex((item) => item.id === value);
    const destino = {
      ArrowRight: (indice + 1) % items.length,
      ArrowLeft: (indice - 1 + items.length) % items.length,
      Home: 0,
      End: items.length - 1,
    }[e.key];
    if (destino === undefined) return;
    e.preventDefault();
    onChange(items[destino].id);
    const botones = e.currentTarget.querySelectorAll('[role="tab"]');
    botones[destino]?.focus();
  };

  return (
    <div role="tablist" aria-label={ariaLabel} onKeyDown={alTeclear} className={`sigem-tabs sigem-tabs--${variant} ${className}`.trim()}>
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
