// ─────────────────────────────────────────────────────────────────────────────
// Usuarios.jsx — Gestión de Usuarios (rol ADM)
//
// Funcionalidades:
//   • Tabla ordenada por rol
//   • Filtro por rol mediante tabs
//   • Búsqueda por texto (nombre, apellido, DNI)
//   • Toggle de estado activo/inactivo
//   • Alta y edición de usuario en modal
//   • Exportación a PDF (excluye ADM)
// ─────────────────────────────────────────────────────────────────────────────

import React, { useEffect, useState } from 'react';
import jsPDF from 'jspdf';
import autoTable from 'jspdf-autotable';
import Sidebar from '../components/Sidebar';
import { usuarioService } from '../services/api';
import Tabs from '../components/ui/Tabs';
import { reglas, validar, hayErrores, MENSAJE_REVISAR } from '../utils/validaciones';
import useConfirm from '../hooks/useConfirm';
import Modal from '../components/ui/Modal';

// ─── Constantes de dominio ────────────────────────────────────────────────────

// Orden visual de los roles (de mayor a menor jerarquía operativa)
const ROL_ORDEN = {
  JEF: 1,
  DES: 3,
  ENF: 4,
  DIR: 5,
  ADM: 99, // el ADM siempre va último (y se excluye del PDF)
};

const ROL_LABELS = {
  ADM: 'Administrador',
  DES: 'Despachador',
  ENF: 'Enfermero',
  JEF: 'Coordinador de Enfermería',
  DIR: 'Directivo',
};

const ROL_COLORS = {
  ADM: { bg: 'var(--color-info-soft)', color: '#5B21B6' },
  DES: { bg: 'var(--color-info-soft)', color: 'var(--color-info)' },
  ENF: { bg: 'var(--color-success-soft)', color: 'var(--color-success-strong)' },
  JEF: { bg: 'var(--color-warning-soft)', color: 'var(--color-warning-strong)' },
  DIR: { bg: 'var(--color-danger-soft)', color: 'var(--color-danger-strong)' },
};

// Tabs de filtro: "TODOS" más cada rol existente
const TABS = [
  { key: 'TODOS', label: 'Todos' },
  { key: 'JEF',   label: 'Coordinador de Enfermería' },
  { key: 'DES',   label: 'Despachador' },
  { key: 'ENF',   label: 'Enfermero' },
  { key: 'DIR',   label: 'Directivo' },
  { key: 'ADM',   label: 'Administrador' },
];

const ROLES_FORMULARIO = ['ADM', 'DES', 'ENF', 'JEF', 'DIR'];

const esquemaUsuario = (modo) => ({
  nombre:   [reglas.requerido('El nombre es obligatorio.'), reglas.nombrePersona, reglas.largoMaximo(100)],
  apellido: [reglas.requerido('El apellido es obligatorio.'), reglas.nombrePersona, reglas.largoMaximo(100)],
  dni:      [reglas.requerido('El DNI es obligatorio.'), reglas.dni],
  telefono: [reglas.telefono],
  username: [reglas.requerido('El nombre de usuario es obligatorio.'), reglas.usuario],
  email:    [reglas.requerido('El correo electrónico es obligatorio.'), reglas.email, reglas.largoMaximo(255)],
  // Al crear, la contraseña la genera el sistema y se envía por mail; acá solo se valida la opcional de edición.
  password: [modo === 'editar' && reglas.passwordSegura],
});

const EMPTY_FORM = {
  username:  '',
  nombre:    '',
  apellido:  '',
  dni:       '',
  email:     '',
  telefono:  '',
  rol:       'ENF',
  password:  '',
};

// ─── Componente principal ─────────────────────────────────────────────────────

export default function Usuarios() {
  const confirmar = useConfirm();
  const [lista, setLista]         = useState([]);
  const [busqueda, setBusqueda]   = useState('');
  const [tabActivo, setTabActivo] = useState('TODOS');
  const [modal, setModal]         = useState(null); // null | 'crear' | 'editar'
  const [form, setForm]           = useState(EMPTY_FORM);
  const [erroresCampo, setErroresCampo] = useState({});
  const [editId, setEditId]       = useState(null);
  const [loading, setLoading]     = useState(false);
  const [msg, setMsg]             = useState('');
  const [error, setError]         = useState('');
  const [confirmId, setConfirmId] = useState(null);
  const [formatoExportacion, setFormatoExportacion] = useState('PDF');

  useEffect(() => { cargar(); }, []);

  // ─── Carga ──────────────────────────────────────────────────

  const cargar = async () => {
    try {
      const res = await usuarioService.listar();
      setLista(res.data);
    } catch {
      mostrarError('No se pudo cargar la lista de usuarios.');
    }
  };

  // ─── Mensajes ───────────────────────────────────────────────

  const mostrarMsg   = (t) => { setMsg(t);   setTimeout(() => setMsg(''),   3500); };
  const mostrarError = (t) => { setError(t); setTimeout(() => setError(''), 4500); };

  // ─── Filtro y orden ─────────────────────────────────────────
  //
  // 1. Filtrar por tab de rol
  // 2. Filtrar por texto de búsqueda
  // 3. Ordenar por jerarquía de rol y luego alfabéticamente
  //
  const listaFiltrada = lista
    .filter(u => tabActivo === 'TODOS' || u.rol === tabActivo)
    .filter(u => {
      if (!busqueda.trim()) return true;
      const q = busqueda.toLowerCase();
      return (
        u.username?.toLowerCase().includes(q) ||
        u.nombre?.toLowerCase().includes(q)   ||
        u.apellido?.toLowerCase().includes(q) ||
        u.dni?.includes(q)
      );
    })
    .sort((a, b) => {
      // Primero por jerarquía de rol
      const ordenA = ROL_ORDEN[a.rol] ?? 50;
      const ordenB = ROL_ORDEN[b.rol] ?? 50;
      if (ordenA !== ordenB) return ordenA - ordenB;
      // Dentro del mismo rol, ordenar alfabéticamente por apellido
      return (a.apellido || '').localeCompare(b.apellido || '', 'es');
    });


  // ─── Modales ─────────────────────────────────────────────────

  const abrirCrear = () => {
    setError('');
    setErroresCampo({});
    setForm(EMPTY_FORM);
    setModal('crear');
  };

  const abrirEditar = (u) => {
    setError('');
    setErroresCampo({});
    setForm({
      username:  u.username  || '',
      nombre:    u.nombre    || '',
      apellido:  u.apellido  || '',
      dni:       u.dni       || '',
      email:     u.email     || '',
      telefono:  u.telefono  || '',
      rol:       u.rol       || 'ENF',
      password:  '',          // no se muestra la contraseña actual
    });
    setEditId(u.id);
    setModal('editar');
  };

  // ─── Guardar ─────────────────────────────────────────────────

  const guardar = async () => {
    setError('');

    const errores = validar(form, esquemaUsuario(modal));
    setErroresCampo(errores);
    if (hayErrores(errores)) { setError(MENSAJE_REVISAR); return; }

    setLoading(true);
    try {
      const payload = { ...form };
      // Al crear no se envía contraseña (la genera el sistema); en edición, solo si se ingresó una nueva
      if (modal === 'crear' || !payload.password.trim()) {
        delete payload.password;
      }

      if (modal === 'crear') {
        const res = await usuarioService.crear(payload);
        avisarEnvioCredenciales(res.data, 'Usuario creado');
      } else {
        await usuarioService.modificar(editId, payload);
        mostrarMsg('Usuario modificado correctamente');
      }
      setModal(null);
      cargar();
    } catch (e) {
      setError(e.response?.data?.message || 'Error al guardar el usuario');
    } finally {
      setLoading(false);
    }
  };

  // ─── Credenciales por mail ───────────────────────────────────

  const avisarEnvioCredenciales = (data, accion) => {
    const detalle = data?.mensaje || '';
    if (data?.envioMail === 'ENVIADO') {
      mostrarMsg(`${accion}. ${detalle}`);
    } else {
      // Si el mail no salió, el aviso queda visible hasta cerrarlo o hacer otra acción.
      setError(`${accion}, pero ${detalle.charAt(0).toLowerCase()}${detalle.slice(1)}`);
    }
  };

  const reenviarCredenciales = async (u) => {
    if (!(await confirmar({ titulo: 'Reenviar credenciales', mensaje: `Se genera una contraseña temporal nueva para ${u.username} y se envía a ${u.email}. La contraseña actual deja de funcionar.`, textoConfirmar: 'Reenviar' }))) return;
    try {
      const res = await usuarioService.reenviarCredenciales(u.id);
      avisarEnvioCredenciales(res.data, 'Credenciales regeneradas');
    } catch (e) {
      mostrarError(e.response?.data?.message || 'No se pudieron reenviar las credenciales');
    }
  };

  // ─── Toggle activo/inactivo ──────────────────────────────────

  const toggleEstado = async (u) => {
    try {
      await usuarioService.cambiarEstado(u.id, !u.activo);
      mostrarMsg(`Usuario ${!u.activo ? 'activado' : 'desactivado'}`);
      cargar();
    } catch {
      mostrarError('No se pudo cambiar el estado del usuario');
    }
  };

  // ─── Eliminar ────────────────────────────────────────────────

  const eliminar = async (id) => {
    try {
      const { data } = await usuarioService.eliminar(id);
      // Sin historial se borra; con historial se da de baja (queda inactivo) para conservar los registros.
      mostrarMsg(data?.resultado === 'DESACTIVADO'
        ? `${data.message}`
        : 'Usuario eliminado');
      setConfirmId(null);
      cargar();
    } catch (e) {
      mostrarError(e.response?.data?.message || 'Error al eliminar el usuario');
      setConfirmId(null);
    }
  };

  const obtenerUsuariosParaExportar = () => {
    return lista
      .filter(u => u.rol !== 'ADM')
      .filter(u => tabActivo === 'TODOS' || u.rol === tabActivo)
      .filter(u => {
        if (!busqueda.trim()) return true;
        const q = busqueda.toLowerCase();
        return (
          u.username?.toLowerCase().includes(q) ||
          u.nombre?.toLowerCase().includes(q) ||
          u.apellido?.toLowerCase().includes(q) ||
          u.dni?.includes(q)
        );
      })
      .sort((a, b) => {
        const ordenA = ROL_ORDEN[a.rol] ?? 50;
        const ordenB = ROL_ORDEN[b.rol] ?? 50;
        if (ordenA !== ordenB) return ordenA - ordenB;
        return (a.apellido || '').localeCompare(b.apellido || '', 'es');
      });
  };

  // ─── Exportar PDF ────────────────────────────────────────────
  //
  // Decisión: excluimos al ADM del PDF porque es información
  // sensible de configuración del sistema, no operativa.
  //
  // Ordenamos igual que la tabla: por jerarquía de rol.
  //
  const exportarPDF = () => {
    const usuariosParaPDF = obtenerUsuariosParaExportar();

    if (usuariosParaPDF.length === 0) {
      mostrarError('No hay usuarios para exportar con el filtro actual.');
      return;
    }

    // Título y nombre de archivo dinámicos según el tab activo
    const tituloPDF = tabActivo === 'TODOS'
      ? 'Listado de Personal Operativo'
      : `Listado de Personal — ${ROL_LABELS[tabActivo]}`;

    const doc = new jsPDF({ orientation: 'landscape', unit: 'mm', format: 'a4' });

    // ── Encabezado del documento ──
    doc.setFillColor(15, 42, 42);
    doc.rect(0, 0, 297, 22, 'F');

    doc.setTextColor(255, 255, 255);
    doc.setFontSize(16);
    doc.setFont('helvetica', 'bold');
    doc.text('SIGEM — Sistema Integral de Gestión de Emergencias Médicas', 14, 10);

    doc.setFontSize(10);
    doc.setFont('helvetica', 'normal');
    doc.text(tituloPDF, 14, 17);

    // Fecha de generación alineada a la derecha
    const ahora = new Date().toLocaleString('es-AR', {
      day: '2-digit', month: '2-digit', year: 'numeric',
      hour: '2-digit', minute: '2-digit',
    });
    doc.text(`Generado: ${ahora}`, 283, 17, { align: 'right' });

    // ── Tabla ──
    autoTable(doc, {
      startY: 28,
      head: [[
        { content: 'Apellido', styles: { halign: 'left' } },
        { content: 'Nombre',   styles: { halign: 'left' } },
        { content: 'DNI',      styles: { halign: 'center' } },
        { content: 'Correo electrónico', styles: { halign: 'left' } },
        { content: 'Rol',      styles: { halign: 'center' } },
        { content: 'Estado',   styles: { halign: 'center' } },
      ]],
      body: usuariosParaPDF.map(u => [
        (u.apellido || '').toUpperCase(),
        u.nombre || '',
        u.dni || '—',
        u.email || '—',
        ROL_LABELS[u.rol] || u.rol,
        u.activo ? 'Activo' : 'Inactivo',
      ]),
      headStyles: {
        fillColor: [27, 107, 107],
        textColor: 255,
        fontStyle: 'bold',
        fontSize: 10,
      },
      bodyStyles: {
        fontSize: 9,
        textColor: [40, 40, 40],
      },
      alternateRowStyles: {
        fillColor: [240, 247, 247],
      },
      columnStyles: {
        0: { cellWidth: 45 },
        1: { cellWidth: 40 },
        2: { cellWidth: 30, halign: 'center' },
        3: { cellWidth: 70 },
        4: { cellWidth: 35, halign: 'center' },
        5: { cellWidth: 25, halign: 'center' },
      },
      // Línea divisoria entre grupos de rol
      didParseCell: (data) => {
        if (data.section === 'body' && data.column.index === 0) {
          const fila  = usuariosParaPDF[data.row.index];
          const siguiente = usuariosParaPDF[data.row.index + 1];
          if (fila && siguiente && fila.rol !== siguiente.rol) {
            data.row.cells[0].styles = {
              ...data.row.cells[0].styles,
            };
          }
        }
      },
      // Agrupación visual: fondo diferente por rol
      willDrawCell: (data) => {
        if (data.section === 'body') {
          const fila = usuariosParaPDF[data.row.index];
          if (!fila) return;
          // Color de fila según rol (muy suave)
          const bgPorRol = {
            JEF: [255, 250, 235],
          DES: [235, 248, 255],
            ENF: [235, 250, 240],
            DIR: [255, 235, 238],
          };
          const bg = bgPorRol[fila.rol];
          if (bg) {
            const { doc: d, cell } = data;
            d.setFillColor(...bg);
            d.rect(cell.x, cell.y, cell.width, cell.height, 'F');
          }
        }
      },
      margin: { left: 14, right: 14 },
      tableLineColor: [200, 220, 220],
      tableLineWidth: 0.2,
    });

    // ── Pie de página ──
    const totalPaginas = doc.getNumberOfPages();
    for (let i = 1; i <= totalPaginas; i++) {
      doc.setPage(i);
      doc.setFontSize(8);
      doc.setTextColor(150);
      doc.text(
        `Página ${i} de ${totalPaginas} — Documento generado por SIGEM`,
        148.5, 205, { align: 'center' }
      );
    }

    // ── Resumen al final ──
    const yFinal = doc.lastAutoTable.finalY + 8;
    doc.setFontSize(9);
    doc.setTextColor(80);
    doc.text(
      `Total de personal listado: ${usuariosParaPDF.length} usuario${usuariosParaPDF.length !== 1 ? 's' : ''}`,
      14, yFinal
    );

    const fecha   = new Date().toISOString().split('T')[0];
    const sufijo  = tabActivo === 'TODOS'
      ? 'Todo_el_Personal'
      : ROL_LABELS[tabActivo].replace(/\s+/g, '_');
    const nombreArchivo = `SIGEM_${sufijo}_${fecha}.pdf`;
    doc.save(nombreArchivo);
    mostrarMsg(`PDF generado: ${nombreArchivo}`);
  };

  const exportarCSV = async () => {
    const usuariosParaCSV = obtenerUsuariosParaExportar();

    if (usuariosParaCSV.length === 0) {
      mostrarError('No hay usuarios para exportar con el filtro actual.');
      return;
    }

    try {
      const res = await usuarioService.exportar({
        formato: 'csv',
        rol: tabActivo === 'TODOS' ? '' : tabActivo,
        buscar: busqueda.trim() || undefined,
      });

      const blob = new Blob([res.data], { type: 'text/csv;charset=utf-8;' });
      const url = window.URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      const fecha = new Date().toISOString().split('T')[0];
      const sufijo = tabActivo === 'TODOS'
        ? 'Todo_el_Personal'
        : ROL_LABELS[tabActivo].replace(/\s+/g, '_');
      link.download = `SIGEM_${sufijo}_${fecha}.csv`;
      document.body.appendChild(link);
      link.click();
      document.body.removeChild(link);
      window.URL.revokeObjectURL(url);
      mostrarMsg(`CSV generado: ${link.download}`);
    } catch {
      mostrarError('No se pudo generar el archivo CSV.');
    }
  };

  const exportarSeleccionado = async () => {
    if (formatoExportacion === 'CSV') {
      await exportarCSV();
    } else {
      exportarPDF();
    }
  };

  // ─── Etiqueta dinámica del botón de exportación ─────────────
  const LABEL_EXPORT_POR_ROL = {
    TODOS: { PDF: 'Exportar PDF', CSV: 'Exportar CSV' },
    JEF:   { PDF: 'Exportar PDF — Coordinadores de Enfermería', CSV: 'Exportar CSV — Coordinadores de Enfermería' },
    DES:   { PDF: 'Exportar PDF — Despachadores', CSV: 'Exportar CSV — Despachadores' },
    ENF:   { PDF: 'Exportar PDF — Enfermeros', CSV: 'Exportar CSV — Enfermeros' },
    DIR:   { PDF: 'Exportar PDF — Directivos', CSV: 'Exportar CSV — Directivos' },
    ADM:   { PDF: 'Exportar PDF — Administradores', CSV: 'Exportar CSV — Administradores' },
  };
  const labelExport = LABEL_EXPORT_POR_ROL[tabActivo]?.[formatoExportacion] ?? `Exportar ${formatoExportacion}`;
  const hayUsuariosExportables = obtenerUsuariosParaExportar().length > 0;

  // ─── Render ──────────────────────────────────────────────────

  return (
    <div style={S.page}>
      <Sidebar />

      <main style={S.main}>

        {/* Header */}
        <header className="sigem-sticky-top" style={S.header}>
          <div>
            <h1 style={S.h1}>Gestión de Usuarios</h1>
          </div>
          <div style={{ display: 'flex', gap: '10px', alignItems: 'center', flexWrap: 'wrap' }}>
            <div style={S.exportSelector}>
              {['PDF', 'CSV'].map(tipo => (
                <button
                  key={tipo}
                  onClick={() => setFormatoExportacion(tipo)}
                  style={{
                    ...S.exportOption,
                    ...(formatoExportacion === tipo ? S.exportOptionActive : {}),
                  }}
                >
                  {tipo === 'PDF' ? 'PDF' : 'CSV'}
                </button>
              ))}
            </div>
            <button
              onClick={exportarSeleccionado}
              disabled={!hayUsuariosExportables}
              style={{
                ...S.btnPDF,
                ...(!hayUsuariosExportables ? S.btnPDFDisabled : {}),
              }}
            >
              {formatoExportacion === 'CSV' ? '📊' : '📄'} {labelExport}
            </button>
            <button onClick={abrirCrear} style={S.btnPrimary}>
              + Nuevo Usuario
            </button>
          </div>
        </header>

        {/* Mensajes */}
        {msg   && <div style={S.msgBar}>{msg}</div>}
        {error && <div style={S.errorBar}>{error}</div>}

        {/* ── Tabs de filtro por rol ── */}
        <Tabs
          variant="pill"
          ariaLabel="Filtrar usuarios por rol"
          value={tabActivo}
          onChange={setTabActivo}
          items={TABS.map((t) => ({ id: t.key, label: t.label }))}
        />

        {/* ── Barra de búsqueda ── */}
        <div style={S.searchRow}>
          <input
            style={S.searchInput}
            placeholder="Buscar por usuario, nombre, apellido o DNI..."
            value={busqueda}
            onChange={e => setBusqueda(e.target.value)}
          />
          {busqueda && (
            <button onClick={() => setBusqueda('')} style={S.btnLimpiar}>
              Limpiar
            </button>
          )}
        </div>

        {/* ── Tabla con scroll horizontal en pantallas pequeñas ── */}
        <div style={S.tableCard}>
          <div style={S.tableScrollWrapper} className="overflow-x-auto w-full block">
            <table style={S.table} className="min-w-max">
            <thead>
              <tr style={S.tableHead}>
                {['Usuario','Nombre','DNI','Correo electrónico','Rol','Estado','Acciones'].map(h => (
                  <th key={h} style={{ ...S.th, ...(h === 'DNI' || h === 'Rol' || h === 'Estado' || h === 'Acciones' ? S.thNoWrap : {}) }}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {listaFiltrada.length === 0 && (
                <tr>
                  <td colSpan={7} style={S.empty}>
                    {busqueda
                      ? `No se encontraron usuarios para "${busqueda}".`
                      : `No hay usuarios con rol ${ROL_LABELS[tabActivo] || ''} registrados.`}
                  </td>
                </tr>
              )}

              {listaFiltrada.map((u, idx) => {
                const rolAnterior   = idx > 0 ? listaFiltrada[idx - 1].rol : null;
                const esPrimerDeRol = tabActivo === 'TODOS' && u.rol !== rolAnterior;
                const rolColor      = ROL_COLORS[u.rol] || { bg: 'var(--color-page-bg)', color: 'var(--color-text-primary)' };

                // KEY en el Fragment es OBLIGATORIO para que React no desmonte
                // la tabla al cambiar de tab. Sin key, React pierde el árbol del DOM.
                return (
                  <React.Fragment key={u.id}>
                    {esPrimerDeRol && (
                      <tr style={S.groupRow}>
                        <td colSpan={7} style={{
                          ...S.groupCell,
                          background: rolColor.bg,
                          color:      rolColor.color,
                        }}>
                          <span style={S.groupLabel}>
                            {ROL_LABELS[u.rol] || u.rol}
                            <span style={S.groupCount}>
                              {lista.filter(x => x.rol === u.rol).length}
                            </span>
                          </span>
                        </td>
                      </tr>
                    )}

                    <tr style={S.tr}>
                      <td style={{ ...S.td, fontWeight: '600', color: 'var(--color-text-primary)' }}>
                        {u.username}
                      </td>
                      <td style={S.td}>
                        {u.apellido?.toUpperCase()}, {u.nombre}
                      </td>
                      <td style={S.td}>{u.dni || '—'}</td>
                      <td style={S.td}>{u.email}</td>
                      <td style={S.td}>
                        <span style={{
                          ...S.rolBadge,
                          background: rolColor.bg,
                          color:      rolColor.color,
                        }}>
                          {ROL_LABELS[u.rol] || u.rol}
                        </span>
                      </td>
                      <td style={S.td}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                          {/* Toggle */}
                          <button
                            type="button"
                            role="switch"
                            aria-checked={Boolean(u.activo)}
                            aria-label={`Usuario ${u.username} activo`}
                            onClick={() => toggleEstado(u)}
                            title={u.activo ? 'Desactivar usuario' : 'Activar usuario'}
                            style={{
                              ...S.toggle,
                              padding: 0,
                              border: 0,
                              background: u.activo ? 'var(--color-primary)' : 'var(--color-border-input)',
                              cursor: 'pointer',
                            }}
                          >
                            <span aria-hidden="true" style={{
                              ...S.toggleThumb,
                              left: 0,
                              transform: u.activo ? 'translateX(21px)' : 'translateX(3px)',
                            }} />
                          </button>
                          <span style={{ fontSize: 'var(--font-size-xs)', fontWeight: 600, color: u.activo ? 'var(--color-success-strong)' : 'var(--color-text-muted)' }}>
                            {u.activo ? 'Activo' : 'Inactivo'}
                          </span>
                        </div>
                      </td>
                      <td style={S.td}>
                        <div style={S.actions}>
                          <button onClick={() => abrirEditar(u)} style={S.btnEdit}>
                            Editar
                          </button>
                          <button onClick={() => reenviarCredenciales(u)} style={S.btnEdit}
                            title="Genera una contraseña temporal nueva y la envía por mail">
                            Reenviar credenciales
                          </button>
                          <button onClick={() => setConfirmId(u.id)} style={S.btnDanger}>
                            Eliminar
                          </button>
                        </div>
                      </td>
                    </tr>
                  </React.Fragment>
                );
              })}
            </tbody>
          </table>
          </div>
        </div>
      </main>

      {/* ── Modal Crear / Editar ──────────────────────────────── */}
      {modal && (
        <Modal open sinMarco onClose={() => setModal(null)} panelStyle={S.modal} etiqueta="Formulario de usuario">
            <h3 style={S.modalTitle}>
              {modal === 'crear' ? 'Nuevo Usuario' : 'Editar Usuario'}
            </h3>

            {error && <div style={{ ...S.errorBar, marginBottom: '16px' }}>{error}</div>}

            <p style={S.sectionLabel}>Datos personales</p>
            <div style={S.grid2}>
              <Field label="Nombre *" error={erroresCampo.nombre}>
                <input style={S.input} className={erroresCampo.nombre ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.nombre)} value={form.nombre}
                  onChange={e => setForm({ ...form, nombre: e.target.value })}
                  placeholder="Ej: Juan" />
              </Field>
              <Field label="Apellido *" error={erroresCampo.apellido}>
                <input style={S.input} className={erroresCampo.apellido ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.apellido)} value={form.apellido}
                  onChange={e => setForm({ ...form, apellido: e.target.value })}
                  placeholder="Ej: Pérez" />
              </Field>
              <Field label="DNI *" error={erroresCampo.dni}>
                <input style={S.input} className={erroresCampo.dni ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.dni)} value={form.dni}
                  onChange={e => setForm({ ...form, dni: e.target.value })}
                  placeholder="Ej: 30123456" maxLength={10} required />
              </Field>
              <Field label="Teléfono" error={erroresCampo.telefono}>
                <input style={S.input} className={erroresCampo.telefono ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.telefono)} value={form.telefono}
                  onChange={e => setForm({ ...form, telefono: e.target.value })}
                  placeholder="Ej: 3512345678" />
              </Field>
            </div>

            <p style={S.sectionLabel}>Datos de acceso</p>
            <div style={S.grid2}>
              <Field label="Nombre de usuario *" error={erroresCampo.username}>
                <input style={S.input} className={erroresCampo.username ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.username)} value={form.username}
                  onChange={e => setForm({ ...form, username: e.target.value })}
                  placeholder="Ej: juan.perez"
                  disabled={modal === 'editar'} />
              </Field>
              <Field label="Correo electrónico *" error={erroresCampo.email}>
                <input style={S.input} className={erroresCampo.email ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.email)} type="email" value={form.email}
                  onChange={e => setForm({ ...form, email: e.target.value })}
                  placeholder="Ej: juan@sigem.com" />
              </Field>
              <Field label="Rol *">
                <select style={S.input} value={form.rol}
                  onChange={e => setForm({ ...form, rol: e.target.value })}>
                  {ROLES_FORMULARIO.map(r => (
                    <option key={r} value={r}>{ROL_LABELS[r]}</option>
                  ))}
                </select>
              </Field>
              {modal === 'crear' ? (
                <p style={S.notaCredenciales}>
                  El sistema genera una contraseña temporal y la envía al correo del usuario.
                  En el primer ingreso se le pide elegir una propia.
                </p>
              ) : (
                <Field label="Nueva contraseña (opcional)" error={erroresCampo.password}>
                  <input style={S.input} className={erroresCampo.password ? 'campo-invalido' : undefined} aria-invalid={Boolean(erroresCampo.password)} type="password" value={form.password}
                    onChange={e => setForm({ ...form, password: e.target.value })}
                    placeholder="Vacío = no cambiar. El usuario deberá cambiarla al ingresar" />
                </Field>
              )}
            </div>

            <div style={S.modalActions}>
              <button onClick={() => { setModal(null); setError(''); }} style={S.btnSecondary}>
                Cancelar
              </button>
              <button onClick={guardar} style={S.btnPrimary} disabled={loading}>
                {loading ? 'Guardando...' : 'Guardar'}
              </button>
            </div>
          </Modal>
      )}

      {/* ── Modal Confirmar Eliminación ───────────────────────── */}
      {confirmId && (
        <Modal open sinMarco onClose={() => setConfirmId(null)} panelStyle={{ ...S.modal, maxWidth: '400px', textAlign: 'center' }} etiqueta="Confirmar acción">
            <div style={{ fontSize: '48px', marginBottom: '12px' }}>⚠️</div>
            <h3 style={{ ...S.modalTitle, justifyContent: 'center' }}>
              ¿Eliminar usuario?
            </h3>
            <p style={{ color: 'var(--color-text-muted)', fontSize: '14px', marginBottom: '24px' }}>
              El usuario pierde el acceso al sistema. Si no tiene registros, se borra definitivamente;
              si tiene historial (guardias, incidentes, pedidos), se da de baja y queda inactivo para conservar los informes.
            </p>
            <div style={{ display: 'flex', gap: '12px', justifyContent: 'center' }}>
              <button onClick={() => setConfirmId(null)} style={S.btnSecondary}>Cancelar</button>
              <button
                onClick={() => eliminar(confirmId)}
                style={{ ...S.btnPrimary, background: 'var(--color-danger)' }}
              >
                Sí, eliminar
              </button>
            </div>
          </Modal>
      )}
    </div>
  );
}

// ─── Sub-componente Field ─────────────────────────────────────────────────────

function Field({ label, error, children }) {
  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '5px' }}>
      <label style={{ fontSize: '13px', fontWeight: '600', color: 'var(--color-text-primary)' }}>{label}</label>
      {children}
      {error && <small className="campo-error" role="alert">{error}</small>}
    </div>
  );
}

// ─── Estilos ──────────────────────────────────────────────────────────────────

const S = {
  page:        { display: 'flex', minHeight: '100vh', },
  main:        { flex: 1, background: 'var(--color-surface-hover)', padding: '24px', minWidth: 0 },
  header:      { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: '18px', flexWrap: 'wrap', gap: '12px' },
  h1:          { fontSize: '26px', fontWeight: '700', color: 'var(--color-text-primary)', margin: 0 },
  sub:         { color: 'var(--color-border-input)', margin: '4px 0 0', fontSize: '13px' },

  // Tabs + PDF row
  tabsRow:        { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '14px', gap: '12px', flexWrap: 'wrap' },

  // Búsqueda
  searchRow:   { display: 'flex', gap: '8px', marginBottom: '16px' },
  searchInput: { flex: 1, padding: '11px 16px', borderRadius: '8px', border: '1.5px solid var(--color-primary-soft)', fontSize: '14px', outline: 'none', background: 'var(--color-surface)' },
  btnLimpiar:  { padding: '11px 18px', borderRadius: '8px', border: '1.5px solid var(--color-primary-soft)', background: 'var(--color-surface)', cursor: 'pointer', fontSize: '14px', color: 'var(--color-text-muted)' },

  // Mensajes
  msgBar:      { background: 'var(--color-success-soft)', border: '1px solid var(--color-success-soft)', color: 'var(--color-success)', padding: '12px 16px', borderRadius: '8px', marginBottom: '16px', fontSize: '14px' },
  errorBar:    { background: 'var(--color-danger-soft)', border: '1px solid #EF9A9A', color: 'var(--color-danger)', padding: '12px 16px', borderRadius: '8px', marginBottom: '16px', fontSize: '14px' },

  // Tabla
  tableCard:   { background: 'var(--color-surface)', borderRadius: '12px', boxShadow: '0 2px 8px rgba(0,0,0,0.06)', overflow: 'hidden' },
  tableScrollWrapper: { width: '100%', display: 'block', overflowX: 'auto', WebkitOverflowScrolling: 'touch' },
  table:       { width: '100%', minWidth: '1100px', borderCollapse: 'collapse', tableLayout: 'auto' },
  tableHead:   { background: 'var(--color-primary)' },
  th:          { color: 'var(--color-surface)', padding: '13px 14px', textAlign: 'left', fontSize: '13px', fontWeight: '600', whiteSpace: 'nowrap' },
  thNoWrap:    { whiteSpace: 'nowrap' },
  tr:          { borderBottom: '1px solid var(--color-surface-hover)' },
  td:          { padding: '12px 14px', fontSize: '13px', color: 'var(--color-text-primary)', verticalAlign: 'middle', whiteSpace: 'nowrap', wordBreak: 'normal' },
  empty:       { textAlign: 'center', padding: '48px', color: 'var(--color-border-input)', fontSize: '14px' },

  // Separadores de grupo de rol
  groupRow:    {},
  groupCell:   { padding: '6px 14px', fontSize: 'var(--font-size-xxs)', fontWeight: '700', letterSpacing: '0.5px', textTransform: 'uppercase', border: 'none' },
  groupLabel:  { display: 'flex', alignItems: 'center', gap: '8px' },
  groupCount:  { background: 'rgba(0,0,0,0.1)', borderRadius: '20px', padding: '1px 8px', fontSize: 'var(--font-size-xxs)', fontWeight: '700' },

  // Badges
  rolBadge:    { padding: '4px 10px', borderRadius: '20px', fontSize: '12px', fontWeight: '600', whiteSpace: 'nowrap' },

  // Toggle
  toggle:      { width: '40px', height: '22px', borderRadius: '11px', position: 'relative', flexShrink: 0, transition: 'background-color var(--duration-ui) var(--ease-out)' },
  toggleThumb: { position: 'absolute', top: '3px', width: '16px', height: '16px', borderRadius: '50%', background: 'var(--color-surface)', boxShadow: '0 1px 3px rgba(0,0,0,0.3)', transition: 'transform 0.2s' },

  // Botones de acciones en tabla
  actions:     { display: 'flex', gap: '6px', flexWrap: 'wrap', minWidth: '12rem' },
  notaCredenciales: { gridColumn: '1 / -1', margin: 0, padding: '10px 12px', background: 'var(--color-surface-hover)', border: '1px solid var(--color-border)', borderRadius: '8px', color: 'var(--color-primary-strong)', fontSize: '13px', lineHeight: 1.5 },
  btnEdit:     { background: 'var(--color-info-soft)', color: 'var(--color-info)', border: 'none', borderRadius: '6px', padding: '6px 12px', cursor: 'pointer', fontSize: '12px' },
  btnDanger:   { background: 'var(--color-danger-soft)', color: 'var(--color-danger)', border: 'none', borderRadius: '6px', padding: '6px 12px', cursor: 'pointer', fontSize: '12px' },

  // Botones principales
  btnPrimary:  { background: 'linear-gradient(135deg, var(--color-primary), #2A9090)', color: 'var(--color-surface)', border: 'none', borderRadius: '8px', padding: '10px 20px', cursor: 'pointer', fontSize: '14px', fontWeight: '600' },
  btnSecondary:{ background: 'var(--color-surface-hover)', color: 'var(--color-primary)', border: '1.5px solid var(--color-primary)', borderRadius: '8px', padding: '10px 20px', cursor: 'pointer', fontSize: '14px' },
  btnPDF:         { background: 'var(--color-surface)', color: 'var(--color-primary)', border: '1.5px solid var(--color-primary)', borderRadius: '8px', padding: '10px 18px', cursor: 'pointer', fontSize: '14px', fontWeight: '600', display: 'flex', alignItems: 'center', gap: '6px', whiteSpace: 'nowrap' },
  btnPDFDisabled: { background: 'var(--color-surface-alt)', color: 'var(--color-border-input)', border: '1.5px solid var(--color-surface-muted)', cursor: 'not-allowed' },
  exportSelector: { display: 'flex', gap: '6px', background: 'var(--color-surface)', border: '1.5px solid var(--color-primary-soft)', borderRadius: '999px', padding: '4px' },
  exportOption:   { border: 'none', background: 'transparent', color: 'var(--color-text-secondary)', padding: '7px 12px', borderRadius: '999px', cursor: 'pointer', fontSize: '13px', fontWeight: '600' },
  exportOptionActive: { background: 'var(--color-primary)', color: 'var(--color-surface)' },

  // Modal
  overlay:     { position: 'fixed', inset: 0, background: 'rgba(0,0,0,0.5)', display: 'flex', alignItems: 'center', justifyContent: 'center', zIndex: 1000, padding: '20px' },
  modal:       { background: 'var(--color-surface)', borderRadius: '16px', padding: '24px', width: '100%', maxWidth: '660px', maxHeight: '90vh', overflowY: 'auto', boxShadow: '0 20px 60px rgba(0,0,0,0.3)' },
  modalTitle:  { color: 'var(--color-text-primary)', fontSize: '20px', fontWeight: '700', marginBottom: '18px', marginTop: 0, display: 'flex', alignItems: 'center', gap: '8px' },
  sectionLabel:{ fontSize: 'var(--font-size-xxs)', fontWeight: '700', color: 'var(--color-primary)', textTransform: 'uppercase', letterSpacing: '1px', margin: '0 0 12px', borderBottom: '1px solid var(--color-primary-soft)', paddingBottom: '6px' },
  grid2:       { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '14px', marginBottom: '16px' },
  input:       { padding: '10px 12px', borderRadius: '8px', border: '1.5px solid var(--color-primary-soft)', fontSize: '14px', outline: 'none', background: 'var(--color-surface)', color: 'var(--color-text-primary)', width: '100%', boxSizing: 'border-box' },
  modalActions:{ display: 'flex', gap: '12px', justifyContent: 'flex-end', marginTop: '24px' },
};