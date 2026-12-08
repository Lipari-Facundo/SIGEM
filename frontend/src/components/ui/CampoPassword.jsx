import { useState } from 'react';

/** Input de contraseña con botón para mostrarla u ocultarla. Acepta las mismas props que un <input>. */
export default function CampoPassword({ style, ...props }) {
  const [visible, setVisible] = useState(false);
  return (
    <div style={S.wrap}>
      <input {...props} type={visible ? 'text' : 'password'} style={{ ...style, ...S.input }} />
      <button
        type="button"
        style={S.ojo}
        onClick={() => setVisible((actual) => !actual)}
        aria-label={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
        title={visible ? 'Ocultar contraseña' : 'Mostrar contraseña'}
      >
        <span aria-hidden="true">{visible ? '🙈' : '👁'}</span>
      </button>
    </div>
  );
}

const S = {
  wrap: { position: 'relative', display: 'flex', width: '100%' },
  input: { width: '100%', paddingRight: '44px', boxSizing: 'border-box' },
  ojo: {
    position: 'absolute', right: '6px', top: '50%', transform: 'translateY(-50%)',
    width: '34px', height: '34px', border: 'none', background: 'transparent',
    cursor: 'pointer', fontSize: '17px', lineHeight: 1, borderRadius: '6px',
  },
};
