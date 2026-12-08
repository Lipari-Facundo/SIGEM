/** Badge de estado. tone: neutral | primary | success | warning | danger | info. */
export default function StatusBadge({ tone = 'neutral', dot = false, className = '', children, ...props }) {
  const clases = ['ui-badge', tone !== 'neutral' && `ui-badge--${tone}`, className].filter(Boolean).join(' ');
  return (
    <span className={clases} {...props}>
      {dot && <span className="ui-badge__dot" aria-hidden="true" />}
      {children}
    </span>
  );
}
