import { useState } from 'react';
import Icono from './Icono';

/** Input de contraseña con botón para mostrarla u ocultarla. Acepta las mismas props que un <input>. */
export default function CampoPassword({ className = '', ...props }) {
  const [visible, setVisible] = useState(false);
  return (
    <div className="ui-password">
      <input {...props} type={visible ? 'text' : 'password'} className={`ui-input ${className}`.trim()} />
      <button
        type="button"
        className="ui-password__ojo"
        onClick={() => setVisible((actual) => !actual)}
        aria-label={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
        aria-pressed={visible}
        title={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
      >
        <Icono nombre={visible ? 'ojoTachado' : 'ojo'} tamano={18} />
      </button>
    </div>
  );
}
