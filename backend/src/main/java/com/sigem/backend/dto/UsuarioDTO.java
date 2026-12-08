package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import com.sigem.backend.model.Rol;
import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;

public class UsuarioDTO {

    private Long id;
    @Size(max = 50, message = "El usuario no puede superar 50 caracteres")
    @Pattern(regexp = "^$|^[A-Za-z0-9._-]{2,50}$", message = "El usuario debe tener entre 2 y 50 letras, números, punto, guion o guion bajo")
    private String username;
    private String password;
    @Size(max = 100, message = "El nombre no puede superar 100 caracteres")
    @Pattern(regexp = PatronesValidacion.NOMBRE_PERSONA, message = "El nombre solo puede tener letras, espacios, punto, apóstrofo o guion")
    private String nombre;
    @Size(max = 100, message = "El apellido no puede superar 100 caracteres")
    @Pattern(regexp = PatronesValidacion.NOMBRE_PERSONA, message = "El apellido solo puede tener letras, espacios, punto, apóstrofo o guion")
    private String apellido;
    @NotBlank(message = "El DNI es obligatorio")
    @Pattern(regexp = "^\\d{7,8}$", message = "El DNI debe tener 7 u 8 números, sin puntos")
    private String dni;
    @Email(message = "El email no tiene un formato válido")
    @Size(max = 255, message = "El email no puede superar 255 caracteres")
    private String email;
    @Pattern(regexp = "^$|^[0-9+()\\s-]{6,25}$", message = "El teléfono solo puede tener números, espacios, +, guiones y paréntesis")
    private String telefono;
    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
    @Past(message = "La fecha de nacimiento debe ser anterior a hoy")
    private LocalDate fechaNacimiento;
    @Size(max = 500, message = "El domicilio no puede superar 500 caracteres")
    @Pattern(regexp = PatronesValidacion.CON_LETRAS, message = "El domicilio debe incluir letras, no solo números o símbolos")
    private String domicilio;
    private String fotoPerfil;
    @JsonFormat(shape = JsonFormat.Shape.STRING)
    private Rol rol;
    private Boolean disponible;
    private Boolean activo;

    // Getters y Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getApellido() { return apellido; }
    public void setApellido(String apellido) { this.apellido = apellido; }
    public String getDni() { return dni; }
    public void setDni(String dni) { this.dni = dni; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public LocalDate getFechaNacimiento() { return fechaNacimiento; }
    public void setFechaNacimiento(LocalDate fechaNacimiento) { this.fechaNacimiento = fechaNacimiento; }
    public String getDomicilio() { return domicilio; }
    public void setDomicilio(String domicilio) { this.domicilio = domicilio; }
    public String getFotoPerfil() { return fotoPerfil; }
    public void setFotoPerfil(String fotoPerfil) { this.fotoPerfil = fotoPerfil; }
    public Rol getRol() { return rol; }
    public void setRol(Rol rol) { this.rol = rol; }
    public Boolean getDisponible() { return disponible; }
    public void setDisponible(Boolean disponible) { this.disponible = disponible; }
    public Boolean getActivo() { return activo; }
    public void setActivo(Boolean activo) { this.activo = activo; }
}