import axios from 'axios';
import { limpiarSesion } from '../utils/sesion';

const API_ERROR_TRANSLATIONS = {
  'bad credentials': 'Usuario o contraseña incorrectos',
  'dni is required': 'El DNI es obligatorio',
  'name is required': 'El nombre es obligatorio',
  'first name is required': 'El nombre es obligatorio',
  'last name is required': 'El apellido es obligatorio',
};

const localizeApiMessage = (message) => {
  if (typeof message !== 'string') return message;
  return API_ERROR_TRANSLATIONS[message.trim().toLowerCase()] || message;
};

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || 'http://localhost:8081/api',
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('token');
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

api.interceptors.response.use(
  (response) => response,
  (error) => {
    const responseData = error.response?.data;
    if (responseData && typeof responseData === 'object') {
      error.response.data = {
        ...responseData,
        ...(typeof responseData.message === 'string'
          ? { message: localizeApiMessage(responseData.message) }
          : {}),
        ...(typeof responseData.error === 'string'
          ? { error: localizeApiMessage(responseData.error) }
          : {}),
      };
    }

    const isLoginRequest = error.config?.url?.includes('/auth/login');
    if (error.response?.status === 401 && !isLoginRequest) {
      limpiarSesion();
      window.location.href = '/login';
    } else if (error.response?.status === 403 && error.response?.data?.debeCambiarPassword
        && window.location.pathname !== '/cambiar-password') {
      // Contraseña temporal pendiente (p. ej. el admin reenvió credenciales con la sesión abierta):
      // se marca en el usuario guardado para que /cambiar-password no lo devuelva al dashboard.
      try {
        const guardado = JSON.parse(localStorage.getItem('user') || 'null');
        if (guardado) localStorage.setItem('user', JSON.stringify({ ...guardado, debeCambiarPassword: true }));
      } catch {
        limpiarSesion();
      }
      window.location.href = localStorage.getItem('user') ? '/cambiar-password' : '/login';
    }
    return Promise.reject(error);
  }
);

export const tableroService = {
  resumen: (params) => api.get('/tablero/resumen', { params }),
  estadoIa: () => api.get('/tablero/ia/estado'),
  resumenIa: (params) => api.post('/tablero/ia/resumen', null, { params }),
  // Asistente IA (solo DIR): manda los últimos mensajes; el servidor no guarda la conversación
  // El backend corta cada mensaje al minuto; el margen cubre la red.
  chatIa: (pedido, config) => api.post('/tablero/ia/chat', pedido, { timeout: 75000, ...config }),
};

export const authService = {
  login: (credentials) => api.post('/auth/login', credentials),
  cambiarPassword: (data) => api.post('/auth/cambiar-password', data),
  recuperarPassword: (data) => api.post('/auth/recuperar-password', data),
  restablecerPassword: (data) => api.post('/auth/restablecer-password', data),
};

export const usuarioService = {
  listar:            (buscar)    => api.get('/usuarios', { params: buscar ? { buscar } : {} }),
  miPerfil:          ()          => api.get('/usuarios/me'),
  actualizarMiPerfil:(data)      => api.put('/usuarios/me', data),
  crear:             (data)      => api.post('/usuarios', data),
  reenviarCredenciales: (id)     => api.post(`/usuarios/${id}/reenviar-credenciales`),
  modificar:         (id, data)  => api.put(`/usuarios/${id}`, data),
  cambiarEstado:     (id, activo)=> api.put(`/usuarios/${id}/estado`, { activo }),
  eliminar:          (id)        => api.delete(`/usuarios/${id}`),
  exportar:          (params)    => api.get('/usuarios/export', { params, responseType: 'blob' }),
};

export const movilService = {
  listar:           ()           => api.get('/moviles'),
  listarOperativos: ()           => api.get('/moviles/operativos'),
  metricasEstado:   ()           => api.get('/moviles/metricas-estado'),
  registrar:        (data)       => api.post('/moviles', data),
  modificar:        (id, data)   => api.put(`/moviles/${id}`, data),
  cambiarEstado:    (id, estado) => api.put(`/moviles/${id}/estado`, { estadoMovil: estado }),
  darDeBaja:        (id, motivo) => api.put(`/moviles/${id}/baja`, { motivo }),
  listarBajas:      ()           => api.get('/moviles/bajas'),
};

export const inventarioService = {
  miInventario:       ()       => api.get('/inventario/mi-movil'),
  estadoControlGuardia: ()     => api.get('/inventario/mi-movil/estado-control'),
  registrarExcepcionControl: (motivo) => api.post('/inventario/mi-movil/excepcion-control', { motivo }),
  misEquiposMedicos:  ()       => api.get('/inventario/mi-movil/equipos-medicos'),
  inventarioDeMovil:  (movilId) => api.get(`/inventario/movil/${movilId}`),
  inicializar:        (movilId) => api.post(`/inventario/movil/${movilId}/inicializar`),
  registrarConsumo:   (dto)    => api.post('/inventario/consumo', dto),
  miHistorial:        ()       => api.get('/inventario/mi-movil/historial'),
  historialDeMovil:   (movilId) => api.get(`/inventario/movil/${movilId}/historial`),
  sugerenciaReposicion: () => api.get('/inventario/mi-movil/sugerencia-reposicion'),
  crearReposicion:    (dto)    => api.post('/inventario/reposicion', dto),
  misSolicitudes:    ()       => api.get('/inventario/reposicion/mias'),
  miSolicitud:       (id)     => api.get(`/inventario/reposicion/mias/${id}`),
  solicitudesPendientes: ()   => api.get('/inventario/reposicion/pendientes'),
  historialReposiciones: ()   => api.get('/inventario/reposicion/historial'),
  archivarReposicion: (id) => api.patch(`/inventario/reposicion/${id}/archivar`),
  desarchivarReposicion: (id) => api.patch(`/inventario/reposicion/${id}/desarchivar`),
  reposicionesArchivadas: () => api.get('/inventario/reposicion/archivadas'),
  misReposiciones:   (archivadas) => api.get('/inventario/reposicion/mias', { params: { archivadas } }),
  archivarMiReposicion:    (id) => api.patch(`/inventario/reposicion/mias/${id}/archivar`),
  desarchivarMiReposicion: (id) => api.patch(`/inventario/reposicion/mias/${id}/desarchivar`),
  catalogoEdicionSolicitud: (id) => api.get(`/inventario/reposicion/${id}/catalogo-edicion`),
  modificarReposicion: (id, data) => api.put(`/inventario/reposicion/${id}`, data),
  entregarReposicion: (id, data) => api.post(`/inventario/reposicion/${id}/entregas`, data),
  rechazarReposicion: (id, motivo) => api.put(`/inventario/reposicion/${id}/rechazar`, { motivo }),
};

export const reposicionInternaService = {
  catalogo: () => api.get('/inventario/reposicion-interna/catalogo'),
  crear: (data) => api.post('/inventario/reposicion-interna', data),
  historial: () => api.get('/inventario/reposicion-interna'),
  archivadas: () => api.get('/inventario/reposicion-interna/archivadas'),
  historialCompleto: () => api.get('/inventario/reposicion-interna/historial-completo'),
  alternarArchivo: (id) => api.patch(`/inventario/reposicion-interna/${id}/toggle-archivo`),
  actualizar: (id, data) => api.put(`/inventario/reposicion-interna/${id}`, data),
  exportarPdf: (id) => api.get(`/inventario/reposicion-interna/${id}/export/pdf`, { responseType: 'blob' }),
  detalle: (id) => api.get(`/inventario/reposicion-interna/${id}`),
  reabastecer: (id, data) => api.post(`/inventario/reposicion-interna/${id}/reabastecer`, data),
};

export const depositoCentralService = {
  stock: (activo = true) => api.get('/deposito-central/stock', { params: { activo } }),
  catalogo: () => api.get('/deposito-central/catalogo'),
  movimientos: () => api.get('/deposito-central/movimientos'),
  agregarInsumo: (data) => api.post('/deposito-central/stock', data),
  actualizarMinimo: (id, cantidadMinima) => api.put(`/deposito-central/stock/${id}/minimo`, { cantidadMinima }),
  obtenerEdicionInsumo: (id) => api.get(`/insumos/${id}/edicion`),
  actualizarInsumo: (id, data) => api.put(`/insumos/${id}`, data),
  actualizarNombreInsumo: (id, nombre) => api.patch(`/insumos/${id}/nombre`, { nombre }),
  sumarStock: (id, cantidad) => api.post(`/deposito-central/stock/${id}/ingreso`, { cantidad }),
  archivarInsumo: (id) => api.put(`/insumos/${id}/archivar`),
  desarchivarInsumo: (id) => api.put(`/insumos/${id}/desarchivar`),
  registrarMovimiento: (data) => api.post('/deposito-central/movimientos', data),
};

export const existenciasMovilService = {
  listar: () => api.get('/existencias-movil'),
  archivadas: () => api.get('/existencias-movil/archivadas'),
  crear: (data) => api.post('/existencias-movil', data),
  actualizar: (id, data) => api.put(`/existencias-movil/${id}`, data),
  alternarArchivo: (id) => api.patch(`/existencias-movil/${id}/toggle-archivo`),
};

export const equipoMedicoService = {
  tipos: () => api.get('/equipos-medicos/tipos'),
  insumosReutilizables: () => api.get('/equipos-medicos/insumos-reutilizables'),
  asociarInsumo: (codigo, insumoId) => api.put(`/equipos-medicos/tipos/${codigo}/insumo`, { insumoId }),
  desvincularInsumo: (codigo) => api.delete(`/equipos-medicos/tipos/${codigo}/insumo`),
  inventario: (params) => api.get('/equipos-medicos/inventario', { params }),
  detalle: (id) => api.get(`/equipos-medicos/${id}`),
  registrar: (data) => api.post('/equipos-medicos', data),
  clasificarTipo: (id, data) => api.put(`/equipos-medicos/${id}/tipo`, data),
  darDeBaja: (id, data) => api.post(`/equipos-medicos/${id}/baja`, data),
  operativos: () => api.get('/equipos-medicos/operativos'),
  historial: (params) => api.get('/equipos-medicos/historial', { params }),
  movimientos: () => api.get('/equipos-medicos/movimientos'),
  asignar: (data) => api.post('/equipos-medicos/movimientos/asignacion', data),
  reemplazar: (data) => api.post('/equipos-medicos/movimientos/reemplazo', data),
  retirar: (data) => api.post('/equipos-medicos/movimientos/retiro', data),
  enviarMantenimiento: (data) => api.post('/equipos-medicos/movimientos/envio-mantenimiento', data),
  corregirMovimiento: (id, data) => api.post(`/equipos-medicos/movimientos/${id}/correcciones`, data),
  mantenimientos: (params) => api.get('/equipos-medicos/mantenimientos', { params }),
  registrarPreventivo: (data) => api.post('/equipos-medicos/mantenimientos', data),
  recibirCorrectivo: (data) => api.post('/equipos-medicos/mantenimientos/recepcion-correctiva', data),
  moviles: () => api.get('/equipos-medicos/moviles'),
  responsables: () => api.get('/equipos-medicos/responsables'),
  disponibles: () => api.get('/equipos/disponibles'),
  asignados: () => api.get('/equipos/asignados'),
  modificarAsignacion: (id, data) => api.put(`/equipos/asignacion/${id}`, data),
  modificarEstado: (id, estado) => api.put(`/equipos/${id}/estado`, { estado }),
  desasignar: (id) => api.put(`/equipos/${id}/desasignar`),
};

let controlAssignmentSnapshot = new Map();

export const controlService = {
  plantilla: async () => {
    const response = await api.get('/controles/mi-movil/plantilla');
    controlAssignmentSnapshot = new Map(
      (response.data || [])
        .filter((item) => item.tipoEquipoSnapshot)
        .map((item) => [item.insumoId, item.asignacionEquipoId ?? null]),
    );
    return response;
  },
  crear: (dto) => api.post('/controles', {
    ...dto,
    items: (dto.items || []).map((item) => (
      controlAssignmentSnapshot.has(item.insumoId)
        ? {
          ...item,
          asignacionEquipoId: controlAssignmentSnapshot.get(item.insumoId),
          asignacionEquipoEnviada: true,
        }
        : item
    )),
  }),
  mis:       () => api.get('/controles/mis'),
  listar:    () => api.get('/controles'),
  detalle:   (id) => api.get(`/controles/${id}`),
};

export const guardiaService = {
  listar:    ()       => api.get('/guardias/mias'),
  iniciar:   (data)   => api.post('/guardias', data),
  finalizar: (id)     => api.put(`/guardias/${id}/finalizar`),
  turnos:    ()       => api.get('/guardias/turnos'),
  panelEnfermeros: () => api.get('/guardias/panel-enfermeros'),
};

export const notificacionService = {
  misNotificaciones: () => api.get('/notificaciones/mias'),
  contarNoLeidas:    () => api.get('/notificaciones/mias/no-leidas/count'),
  marcarLeida:       (id) => api.put(`/notificaciones/${id}/leer`),
};

export const incidenteService = {
  listarAsignados:   ()       => api.get('/incidentes/asignados'),
  listarSeguimiento: ()       => api.get('/incidentes/seguimiento'),
  editar:            (id, data) => api.put(`/incidentes/${id}`, data),
  listarGuardias:    ()       => api.get('/incidentes/guardias-disponibles'),
  listarTodos:       ()       => api.get('/incidentes'),
  metricasUGL:       ()       => api.get('/incidentes/metricas-ugl'),
  crear:             (data)   => api.post('/incidentes', data),
  cambiarEstado:     (id, estado) => api.put(`/incidentes/${id}/estado`, { estado }),
  rechazar:          (id, motivo) => api.put(`/incidentes/${id}/rechazar`, { motivo }),
  marcarLlegada:     (id) => api.put(`/incidentes/${id}/llegada`),
  reasignar:         (id, guardiaId) => api.put(`/incidentes/${id}/reasignar`, { guardiaId }),
  cancelar:          (id, motivo) => api.put(`/incidentes/${id}/cancelar`, { motivo }),
  pendientesReasignacion: () => api.get('/incidentes/pendientes-reasignacion'),
  atencionesDel:     ()       => api.get('/incidentes/atenciones-hoy'),
  dashboard:         (params) => api.get('/incidentes/dashboard', { params }),
};

export default api;