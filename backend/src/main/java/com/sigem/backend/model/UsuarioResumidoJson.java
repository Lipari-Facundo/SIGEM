package com.sigem.backend.model;

import com.fasterxml.jackson.annotation.JacksonAnnotationsInside;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Para un {@link Usuario} anidado en otra entidad (incidente, guardia, control, consumo, solicitud):
 * al serializar solo salen id, nombre, apellido, username, rol, activo y disponible.
 * Los datos personales (DNI, mail, teléfono, domicilio, nacimiento, foto) y los de la cuenta
 * se ven únicamente en /usuarios (ADM) y en el perfil propio.
 */
@Target({ ElementType.FIELD, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
@JacksonAnnotationsInside
@JsonIgnoreProperties({
        "password", "authorities", "dni", "email", "telefono", "fechaNacimiento", "domicilio", "fotoPerfil",
        "intentosFallidos", "debeCambiarPassword", "bloqueadoHasta",
        "accountNonExpired", "accountNonLocked", "credentialsNonExpired", "enabled",
        "hibernateLazyInitializer", "handler" })
public @interface UsuarioResumidoJson {
}
