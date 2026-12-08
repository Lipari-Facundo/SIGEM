import { useCallback, useRef, useState } from 'react';
import { ConfirmContext } from './confirmContext';
import Button from './Button';
import Modal from './Modal';

/**
 * Proveedor de confirmaciones: se monta una vez en App.jsx. Las pantallas lo usan
 * con el hook hooks/useConfirm.
 */
export function ConfirmProvider({ children }) {
  const [pedido, setPedido] = useState(null);
  const resolverRef = useRef(null);

  const confirmar = useCallback((opciones) => new Promise((resolve) => {
    // Si había otro pedido abierto (doble clic), se responde "no" para que no quede colgado
    resolverRef.current?.(false);
    resolverRef.current = resolve;
    setPedido(typeof opciones === 'string' ? { mensaje: opciones } : opciones);
  }), []);

  const responder = (valor) => {
    resolverRef.current?.(valor);
    resolverRef.current = null;
    setPedido(null);
  };

  const tono = pedido?.tono === 'danger' ? 'danger' : 'primary';

  return (
    <ConfirmContext.Provider value={confirmar}>
      {children}
      <Modal
        open={Boolean(pedido)}
        onClose={() => responder(false)}
        title={pedido?.titulo || 'Confirmar'}
        size="sm"
        footer={(
          <>
            <Button variant="secondary" onClick={() => responder(false)}>{pedido?.textoCancelar || 'Cancelar'}</Button>
            <Button variant={tono} onClick={() => responder(true)}>{pedido?.textoConfirmar || 'Confirmar'}</Button>
          </>
        )}
      >
        {pedido?.mensaje && <p style={{ whiteSpace: 'pre-line' }}>{pedido.mensaje}</p>}
      </Modal>
    </ConfirmContext.Provider>
  );
}
