/**
 * Catálogo único de etiquetas legibles para los enums que manda el backend, y su tono de
 * badge (components/ui/StatusBadge). Nunca mostrar el enum crudo: usar etiquetaEstado().
 */
const ETIQUETAS = {
  // Generales / reposiciones / solicitudes
  PENDIENTE: 'Pendiente',
  EN_PROCESO: 'En proceso',
  PARCIAL: 'Parcial',
  COMPLETADA: 'Completada',
  COMPLETO: 'Completo',
  ENTREGADA: 'Entregada',
  RECHAZADA: 'Rechazada',
  CANCELADA: 'Cancelada',
  ARCHIVADA: 'Archivada',
  // Incidentes
  PENDIENTE_REASIGNACION: 'Pendiente de reasignación',
  FINALIZADO: 'Finalizado',
  CANCELADO: 'Cancelado',
  RECHAZADO: 'Rechazado',
  ALTA: 'Alta',
  MEDIA: 'Media',
  BAJA: 'Baja',
  // Controles
  CONFORME: 'Conforme',
  CON_NOVEDADES: 'Con novedades',
  // Móviles
  OPERATIVO: 'Operativo',
  EN_SERVICIO: 'En servicio',
  EN_TRASLADO: 'En traslado',
  EN_MANTENIMIENTO: 'En mantenimiento',
  'EN MANTENIMIENTO': 'En mantenimiento',
  FUERA_DE_SERVICIO: 'Fuera de servicio',
  // Equipos médicos
  FUNCIONANDO: 'Funcionando',
  ASIGNADO: 'Asignado',
  AVERIADO: 'Averiado',
  DISPONIBLE: 'Disponible',
  EN_USO: 'En uso',
  EN_REPARACION: 'En reparación',
  CENTRO_REPARACION: 'Centro de reparación',
  RETIRADO_BAJA: 'Retirado (baja)',
  SIN_REGISTRO: 'Sin registro',
  VIGENTE: 'Vigente',
  MANTENIMIENTO: 'Mantenimiento',
  DADO_DE_BAJA: 'Dado de baja',
  PROXIMO_A_VENCER: 'Próximo a vencer',
  VENCIDO: 'Vencido',
  DEPOSITO_ENFERMERIA: 'Depósito de enfermería',
  DEPOSITO_CENTRAL: 'Depósito central',
  MOVIL: 'Móvil',
  REPARACION: 'Reparación',
  // Guardias / insumos
  ACTIVA: 'Activa',
  FINALIZADA: 'Finalizada',
  CENTRAL: 'Central',
  CONSUMIBLE: 'Consumible',
  REUTILIZABLE: 'Reutilizable',
};

const TONOS = {
  success: ['COMPLETADA', 'COMPLETO', 'ENTREGADA', 'FINALIZADO', 'CONFORME', 'OPERATIVO', 'FUNCIONANDO', 'DISPONIBLE', 'ACTIVA'],
  warning: ['PENDIENTE', 'PARCIAL', 'MEDIA', 'CON_NOVEDADES', 'EN_MANTENIMIENTO', 'EN MANTENIMIENTO', 'EN_REPARACION', 'CENTRO_REPARACION', 'PROXIMO_A_VENCER', 'PENDIENTE_REASIGNACION'],
  danger: ['RECHAZADA', 'RECHAZADO', 'ALTA', 'AVERIADO', 'FUERA_DE_SERVICIO', 'VENCIDO', 'DADO_DE_BAJA', 'RETIRADO_BAJA'],
  info: ['EN_PROCESO', 'EN_SERVICIO', 'EN_TRASLADO', 'ASIGNADO', 'EN_USO'],
  neutral: ['CANCELADA', 'CANCELADO', 'ARCHIVADA', 'BAJA', 'FINALIZADA'],
};

const TONO_POR_ESTADO = Object.fromEntries(
  Object.entries(TONOS).flatMap(([tono, estados]) => estados.map((estado) => [estado, tono])),
);

/** "EN_PROCESO" → "En proceso". Valores desconocidos: sin guiones bajos y en oración. */
export function etiquetaEstado(valor) {
  if (valor === null || valor === undefined || valor === '') return '—';
  const clave = String(valor);
  if (ETIQUETAS[clave]) return ETIQUETAS[clave];
  const texto = clave.replaceAll('_', ' ').toLowerCase();
  return texto.charAt(0).toUpperCase() + texto.slice(1);
}

/** Tono de badge para un estado: success | warning | danger | info | neutral. */
export function tonoEstado(valor) {
  return TONO_POR_ESTADO[String(valor)] || 'neutral';
}
