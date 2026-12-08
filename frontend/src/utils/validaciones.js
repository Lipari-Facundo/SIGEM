// Reglas de validación por campo. Mismos formatos que el backend (Bean Validation en los DTOs),
// para mostrar el error debajo de cada campo antes de enviar.
// Cada regla recibe (valor, todosLosValores) y devuelve '' si es válido o el mensaje de error.

const vacio = (valor) => valor === null || valor === undefined || String(valor).trim() === '';
const texto = (valor) => String(valor ?? '').trim();

export const reglas = {
  requerido: (mensaje = 'Este campo es obligatorio.') => (valor) => (vacio(valor) ? mensaje : ''),

  largoMaximo: (maximo) => (valor) => (texto(valor).length > maximo ? `Máximo ${maximo} caracteres.` : ''),

  largoMinimo: (minimo) => (valor) => (!vacio(valor) && texto(valor).length < minimo ? `Mínimo ${minimo} caracteres.` : ''),

  dni: (valor) => (vacio(valor) || /^\d{7,8}$/.test(texto(valor)) ? '' : 'El DNI debe tener 7 u 8 números, sin puntos.'),

  email: (valor) => (vacio(valor) || /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(texto(valor)) ? '' : 'Ingresá un email válido (ej: nombre@dominio.com).'),

  telefono: (valor) => (vacio(valor) || /^[0-9+()\s-]{6,25}$/.test(texto(valor)) ? '' : 'Solo números, espacios, +, guiones y paréntesis (6 a 25).'),

  usuario: (valor) => (vacio(valor) || /^[A-Za-z0-9._-]{2,50}$/.test(texto(valor)) ? '' : 'Usá 2 a 50 letras, números, punto, guion o guion bajo (sin espacios).'),

  // Mismas expresiones que backend/.../dto/PatronesValidacion.java
  nombrePersona: (valor) => (vacio(valor) || /^\p{L}[\p{L} .'-]*$/u.test(texto(valor))
    ? '' : 'Solo letras, espacios, punto, apóstrofo o guion (sin números).'),

  conLetras: (valor) => (vacio(valor) || /\p{L}/u.test(texto(valor))
    ? '' : 'Tiene que incluir letras, no solo números o símbolos.'),

  numeroSerie: (valor) => (vacio(valor) || /^[A-Za-z0-9][A-Za-z0-9 ./_-]*$/.test(texto(valor))
    ? '' : 'Solo letras, números, espacios, punto, barra o guiones.'),

  patente: (valor) => (vacio(valor) || /^([A-Z]{3}\d{3}|[A-Z]{2}\d{3}[A-Z]{2})$/i.test(texto(valor).replace(/[\s-]/g, ''))
    ? '' : 'Formato AA123BB o ABC123.'),

  entero: ({ min, max, mensaje } = {}) => (valor) => {
    if (vacio(valor)) return '';
    const numero = Number(valor);
    if (!Number.isInteger(numero)) return mensaje || 'Ingresá un número entero.';
    if (min !== undefined && numero < min) return mensaje || `Debe ser ${min} o más.`;
    if (max !== undefined && numero > max) return mensaje || `Debe ser ${max} o menos.`;
    return '';
  },

  fechaNoFutura: (valor) => {
    if (vacio(valor)) return '';
    return String(valor).slice(0, 10) > hoyIso() ? 'La fecha no puede ser futura.' : '';
  },

  fechaPasada: (valor) => {
    if (vacio(valor)) return '';
    return String(valor).slice(0, 10) >= hoyIso() ? 'La fecha debe ser anterior a hoy.' : '';
  },

  passwordSegura: (valor) => {
    if (vacio(valor)) return '';
    const clave = String(valor);
    if (clave.length < 8 || !/[A-Z]/.test(clave) || !/[a-z]/.test(clave) || !/\d/.test(clave)) {
      return 'Mínimo 8 caracteres, con una mayúscula, una minúscula y un número.';
    }
    return '';
  },
};

/** Fecha de hoy (hora local) en formato AAAA-MM-DD, para comparar con inputs type="date". */
export function hoyIso() {
  const hoy = new Date();
  return `${hoy.getFullYear()}-${String(hoy.getMonth() + 1).padStart(2, '0')}-${String(hoy.getDate()).padStart(2, '0')}`;
}

/**
 * Valida un objeto de valores contra un esquema { campo: [regla, ...] }.
 * Devuelve { campo: 'mensaje' } solo con los campos inválidos (primer error de cada uno).
 */
export function validar(valores, esquema) {
  const errores = {};
  Object.entries(esquema).forEach(([campo, lista]) => {
    for (const regla of lista.filter(Boolean)) {
      const mensaje = regla(valores?.[campo], valores);
      if (mensaje) {
        errores[campo] = mensaje;
        break;
      }
    }
  });
  return errores;
}

export const hayErrores = (errores) => Object.keys(errores || {}).length > 0;

export const MENSAJE_REVISAR = 'Revisá los campos marcados en rojo.';
