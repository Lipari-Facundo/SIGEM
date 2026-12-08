package com.sigem.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public class LoginRequestDTO {

    @NotBlank(message = "Ingresá el usuario")

    @Size(max = 100, message = "El usuario no puede superar 100 caracteres")

    private String username;
    @NotBlank(message = "Ingresá la contraseña")
    @Size(max = 200, message = "La contraseña no puede superar 200 caracteres")
    private String password;

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}