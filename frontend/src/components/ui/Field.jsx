import { cloneElement, isValidElement, useId } from 'react';

/**
 * Campo de formulario: une label, ayuda y error con el control (id, aria-describedby,
 * aria-invalid). El control hijo puede ser <Input>, <Select>, <Textarea> o uno propio.
 */
export default function Field({ label, hint, error, required = false, className = '', children }) {
  const id = useId();
  const hintId = hint ? `${id}-ayuda` : undefined;
  const errorId = error ? `${id}-error` : undefined;
  const describedBy = [hintId, errorId].filter(Boolean).join(' ') || undefined;

  const control = isValidElement(children)
    ? cloneElement(children, {
      id: children.props.id || id,
      required: children.props.required ?? required,
      'aria-describedby': describedBy,
      'aria-invalid': error ? true : undefined,
    })
    : children;

  return (
    <div className={`ui-field ${className}`.trim()}>
      {label && (
        <label className="ui-field__label" htmlFor={isValidElement(children) ? (children.props.id || id) : undefined}>
          {label}
          {required && <span className="ui-field__req" aria-hidden="true">*</span>}
        </label>
      )}
      {control}
      {hint && !error && <span id={hintId} className="ui-field__hint">{hint}</span>}
      {error && <span id={errorId} className="campo-error">{error}</span>}
    </div>
  );
}

export function Input({ className = '', ...props }) {
  return <input className={`ui-input ${className}`.trim()} {...props} />;
}

export function Select({ className = '', children, ...props }) {
  return <select className={`ui-input ${className}`.trim()} {...props}>{children}</select>;
}

export function Textarea({ className = '', ...props }) {
  return <textarea className={`ui-input ${className}`.trim()} {...props} />;
}
