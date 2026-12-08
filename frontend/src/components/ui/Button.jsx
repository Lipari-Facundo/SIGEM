/**
 * Botón común. variant: primary | secondary | ghost | danger | danger-ghost.
 * size: sm | md | lg. `loading` lo deshabilita y muestra un spinner.
 */
export default function Button({
  variant = 'primary',
  size = 'md',
  block = false,
  loading = false,
  className = '',
  disabled,
  children,
  ...props
}) {
  const clases = [
    'ui-btn',
    `ui-btn--${variant}`,
    size !== 'md' && `ui-btn--${size}`,
    block && 'ui-btn--block',
    className,
  ].filter(Boolean).join(' ');

  return (
    <button className={clases} disabled={disabled || loading} aria-busy={loading || undefined} {...props}>
      {loading && <span className="ui-btn__spinner" aria-hidden="true" />}
      {children}
    </button>
  );
}
