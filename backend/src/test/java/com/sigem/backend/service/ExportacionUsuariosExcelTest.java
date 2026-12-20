package com.sigem.backend.service;

import com.sigem.backend.model.Rol;
import com.sigem.backend.model.Usuario;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExportacionUsuariosExcelTest {

    private final ExportacionUsuariosExcel exportacion = new ExportacionUsuariosExcel();

    @Test
    void generaUnaPlanillaConEncabezadoYUnaFilaPorUsuarioConElDniComoTexto() throws Exception {
        Usuario enfermera = usuario("Gómez", "Ana", "01234567", "ana@sigem.com", Rol.ENF, true);
        Usuario despachador = usuario("Pérez", "Luis", "30111222", "luis@sigem.com", Rol.DES, false);

        byte[] archivo = exportacion.generar(List.of(enfermera, despachador));

        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(archivo))) {
            Sheet hoja = libro.getSheet("Usuarios");
            assertEquals(2, hoja.getLastRowNum());
            Row encabezado = hoja.getRow(0);
            for (int i = 0; i < ExportacionUsuariosExcel.COLUMNAS.length; i++) {
                assertEquals(ExportacionUsuariosExcel.COLUMNAS[i], encabezado.getCell(i).getStringCellValue());
            }
            Row primera = hoja.getRow(1);
            assertEquals("Gómez", primera.getCell(0).getStringCellValue());
            assertEquals("01234567", primera.getCell(2).getStringCellValue());
            assertEquals("Enfermero", primera.getCell(4).getStringCellValue());
            assertEquals("Activo", primera.getCell(5).getStringCellValue());
            assertEquals("Inactivo", hoja.getRow(2).getCell(5).getStringCellValue());
        }
    }

    @Test
    void sinUsuariosGeneraSoloElEncabezado() throws Exception {
        byte[] archivo = exportacion.generar(List.of());

        try (XSSFWorkbook libro = new XSSFWorkbook(new ByteArrayInputStream(archivo))) {
            assertEquals(0, libro.getSheet("Usuarios").getLastRowNum());
        }
    }

    private Usuario usuario(String apellido, String nombre, String dni, String email, Rol rol, boolean activo) {
        Usuario usuario = new Usuario();
        usuario.setApellido(apellido);
        usuario.setNombre(nombre);
        usuario.setDni(dni);
        usuario.setEmail(email);
        usuario.setRol(rol);
        usuario.setActivo(activo);
        return usuario;
    }
}
