package com.sigem.backend.service;

import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/** Arma el listado de usuarios como planilla Excel (.xlsx). */
@Component
public class ExportacionUsuariosExcel {

    static final String[] COLUMNAS = {"Apellido", "Nombre", "DNI", "Correo electrónico", "Rol", "Estado"};
    private static final int[] ANCHOS = {22, 22, 14, 34, 28, 12};

    public byte[] generar(List<Usuario> usuarios) {
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.createSheet("Usuarios");
            CellStyle estiloEncabezado = estiloEncabezado(libro);

            Row encabezado = hoja.createRow(0);
            for (int i = 0; i < COLUMNAS.length; i++) {
                encabezado.createCell(i).setCellValue(COLUMNAS[i]);
                encabezado.getCell(i).setCellStyle(estiloEncabezado);
            }

            int fila = 1;
            for (Usuario usuario : usuarios) {
                Row row = hoja.createRow(fila++);
                // Todo como texto: el DNI no debe perder ceros ni verse en notación científica
                row.createCell(0).setCellValue(texto(usuario.getApellido()));
                row.createCell(1).setCellValue(texto(usuario.getNombre()));
                row.createCell(2).setCellValue(texto(usuario.getDni()));
                row.createCell(3).setCellValue(texto(usuario.getEmail()));
                row.createCell(4).setCellValue(etiquetaRol(usuario.getRol()));
                row.createCell(5).setCellValue(usuario.isActivo() ? "Activo" : "Inactivo");
            }

            hoja.createFreezePane(0, 1);
            if (!usuarios.isEmpty()) {
                hoja.setAutoFilter(new CellRangeAddress(0, usuarios.size(), 0, COLUMNAS.length - 1));
            }
            // Anchos fijos (en caracteres): autoSizeColumn necesita fuentes del sistema que el contenedor no tiene
            for (int i = 0; i < COLUMNAS.length; i++) {
                hoja.setColumnWidth(i, ANCHOS[i] * 256);
            }

            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el archivo Excel", e);
        }
    }

    public static String etiquetaRol(Rol rol) {
        if (rol == null) return "Sin rol";
        return switch (rol) {
            case JEF -> "Coordinador de Enfermería";
            case DES -> "Despachador";
            case ENF -> "Enfermero";
            case DIR -> "Directivo";
            case ADM -> "Administrador";
        };
    }

    private static CellStyle estiloEncabezado(XSSFWorkbook libro) {
        Font negrita = libro.createFont();
        negrita.setBold(true);
        CellStyle estilo = libro.createCellStyle();
        estilo.setFont(negrita);
        estilo.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        estilo.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        return estilo;
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor;
    }
}
