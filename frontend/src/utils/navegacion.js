/**
 * Secciones del sistema: las usan la barra lateral y los accesos rápidos del inicio.
 * `roles` debe coincidir con las rutas de App.jsx. `requiresCentralShift`: para JEF solo
 * se muestran con la guardia central activa.
 */
export const SECCIONES = [
  { path: '/dashboard', label: 'Inicio', icon: 'inicio', roles: ['ADM', 'ENF', 'JEF', 'DES', 'DIR'] },
  { path: '/tablero', label: 'Tablero gerencial', icon: 'tablero', roles: ['DIR', 'ADM'], desc: 'Indicadores de incidentes, flota e insumos' },
  { path: '/guardias', label: 'Guardia', icon: 'guardia', roles: ['ENF', 'JEF', 'DES'], desc: 'Iniciá o cerrá tu guardia' },
  { path: '/panel-enfermeros', label: 'Panel de enfermeros', icon: 'equipo', roles: ['JEF'], desc: 'Actividad de los enfermeros en guardia' },
  { path: '/inventario', label: 'Inventario del móvil', icon: 'mochila', roles: ['ENF'], desc: 'Stock, uso de insumos y pedidos' },
  { path: '/control-movil', label: 'Control del móvil', icon: 'control', roles: ['ENF'], desc: 'Checklist de inicio de guardia' },
  { path: '/informes-control', label: 'Informes de control', icon: 'informe', roles: ['JEF', 'ADM', 'DIR'], requiresCentralShift: true, desc: 'Controles realizados por móvil' },
  { path: '/existencias-movil', label: 'Existencias del móvil', icon: 'caja', roles: ['JEF'], desc: 'Plantilla de stock de los móviles' },
  { path: '/solicitudes-reposicion', label: 'Reposiciones', icon: 'portapapeles', roles: ['ADM', 'JEF', 'ENF'], requiresCentralShift: true, desc: 'Pedidos de reposición de los móviles' },
  { path: '/reposicion-interna-enfermeria', label: 'Solicitud interna', icon: 'recibo', roles: ['ADM', 'JEF'], requiresCentralShift: true, desc: 'Pedidos de enfermería a farmacia' },
  { path: '/deposito-central', label: 'Depósito central', icon: 'deposito', roles: ['JEF', 'ADM'], requiresCentralShift: true, desc: 'Existencias y movimientos' },
  { path: '/equipos-medicos', label: 'Equipos médicos', icon: 'maletin', roles: ['JEF', 'ADM'], desc: 'Inventario, asignación y mantenimiento' },
  { path: '/incidentes', label: 'Incidentes', icon: 'sirena', roles: ['ENF', 'DES'], desc: 'Seguimiento de incidentes' },
  { path: '/usuarios', label: 'Usuarios', icon: 'usuarios', roles: ['ADM'], desc: 'Altas, roles y accesos' },
  { path: '/moviles', label: 'Gestión de móviles', icon: 'ambulancia', roles: ['ADM'], desc: 'Flota y estados' },
];

export const ROL_LABELS = {
  ADM: 'Administrador',
  ENF: 'Enfermero',
  JEF: 'Coordinador de Enfermería',
  DES: 'Despachador',
  DIR: 'Directivo',
};

export function seccionesVisibles(rol, guardiaCentralActiva) {
  return SECCIONES.filter((s) => s.roles.includes(rol)
    && (!s.requiresCentralShift || rol !== 'JEF' || guardiaCentralActiva));
}
