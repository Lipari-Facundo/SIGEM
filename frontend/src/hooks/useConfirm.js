import { useContext } from 'react';
import { ConfirmContext } from '../components/ui/confirmContext';

/**
 * Confirmación con el estilo del sistema (reemplaza a window.confirm):
 *   const confirmar = useConfirm();
 *   if (!(await confirmar({ titulo: '¿Archivar?', mensaje: '...', textoConfirmar: 'Archivar', tono: 'danger' }))) return;
 */
export default function useConfirm() {
  const confirmar = useContext(ConfirmContext);
  if (!confirmar) throw new Error('useConfirm necesita <ConfirmProvider> más arriba en el árbol.');
  return confirmar;
}
