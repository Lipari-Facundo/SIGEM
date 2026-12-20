package com.sigem.backend.config;

import com.sigem.backend.security.JwtAuthFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final UserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final List<String> allowedOrigins;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter,
                          UserDetailsService userDetailsService,
                          PasswordEncoder passwordEncoder,
                          @Value("${sigem.cors.allowed-origins:http://localhost:5173}") List<String> allowedOrigins) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.userDetailsService = userDetailsService;
        this.passwordEncoder = passwordEncoder;
        this.allowedOrigins = allowedOrigins.stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .authorizeHttpRequests(auth -> auth
                // Cierre de una respuesta asíncrona (canal SSE): el pedido ya se autorizó al entrar.
                .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                .requestMatchers("/api/auth/cambiar-password").authenticated()
                // Canal de tiempo real: cualquier sesión válida, cada una con su propia conexión.
                .requestMatchers(HttpMethod.GET, "/api/eventos").authenticated()
                .requestMatchers("/api/auth/**").permitAll()

                // ── Usuarios ──────────────────────────────────────────────
                .requestMatchers("/api/usuarios/me").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/usuarios/me").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/usuarios/*/estado").hasRole("ADM")
                .requestMatchers("/api/usuarios/**").hasRole("ADM")

                // ── Móviles ───────────────────────────────────────────────
                .requestMatchers(HttpMethod.GET, "/api/moviles/operativos")
                    .hasAnyRole("ADM", "DES", "ENF", "JEF")
                .requestMatchers(HttpMethod.GET, "/api/moviles/bajas").hasRole("ADM")
                .requestMatchers(HttpMethod.GET, "/api/moviles")
                    .hasAnyRole("ADM", "DES")
                .requestMatchers(HttpMethod.POST, "/api/moviles").hasRole("ADM")
                .requestMatchers(HttpMethod.PUT, "/api/moviles/*/estado")
                    .hasAnyRole("ADM", "DES")
                .requestMatchers(HttpMethod.PUT, "/api/moviles/*/baja").hasRole("ADM")
                .requestMatchers(HttpMethod.PUT, "/api/moviles/*").hasRole("ADM")

                // ── Inventario de móviles ───────────────────────────────
                .requestMatchers(HttpMethod.GET, "/api/inventario/mi-movil")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/inventario/movil/*")
                    .hasAnyRole("ADM", "DES")
                .requestMatchers(HttpMethod.POST, "/api/inventario/movil/*/inicializar")
                    .hasRole("ADM")
                .requestMatchers(HttpMethod.POST, "/api/inventario/mi-movil/excepcion-control")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.POST, "/api/inventario/consumo")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/inventario/mi-movil/historial")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/inventario/movil/*/historial")
                    .hasAnyRole("ADM", "DES")
                .requestMatchers(HttpMethod.GET, "/api/inventario/mi-movil/sugerencia-reposicion")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.POST, "/api/inventario/reposicion")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/inventario/reposicion/mias")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.PATCH, "/api/inventario/reposicion/mias/*/archivar",
                        "/api/inventario/reposicion/mias/*/desarchivar")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/inventario/reposicion/pendientes",
                        "/api/inventario/reposicion/historial")
                    .hasAnyRole("ADM", "JEF")
                // Reposiciones: el administrador solo consulta; las gestiona el coordinador (JEF)
                .requestMatchers(HttpMethod.GET, "/api/inventario/reposicion/archivadas")
                    .hasRole("JEF")
                .requestMatchers(HttpMethod.POST, "/api/inventario/reposicion/*/entregas")
                    .hasRole("JEF")
                .requestMatchers(HttpMethod.PUT, "/api/inventario/reposicion/*/rechazar", "/api/inventario/reposicion/*")
                    .hasRole("JEF")
                .requestMatchers(HttpMethod.PATCH, "/api/inventario/reposicion/*/archivar",
                        "/api/inventario/reposicion/*/desarchivar")
                    .hasRole("JEF")
                .requestMatchers(HttpMethod.GET, "/api/inventario/reposicion-interna/historial-completo")
                    .hasRole("ADM")
                .requestMatchers(HttpMethod.POST, "/api/inventario/reposicion-interna")
                    .hasRole("JEF")
                .requestMatchers(HttpMethod.POST, "/api/inventario/reposicion-interna/*/reabastecer")
                    .hasRole("JEF")
                .requestMatchers(HttpMethod.GET, "/api/inventario/reposicion-interna/*")
                    .hasAnyRole("JEF", "ADM")
                .requestMatchers(HttpMethod.PUT, "/api/inventario/reposicion-interna/*")
                    .hasRole("JEF")
                .requestMatchers(HttpMethod.PATCH, "/api/inventario/reposicion-interna/*/toggle-archivo")
                    .hasRole("JEF")

                // ── Depósito central ──────────────────────────────────────
                // El administrador revisa (GET); altas, ingresos, ajustes y ediciones son del coordinador
                .requestMatchers(HttpMethod.GET, "/api/deposito-central/**")
                    .hasAnyRole("ADM", "JEF")
                .requestMatchers("/api/deposito-central/**")
                    .hasRole("JEF")
                .requestMatchers(HttpMethod.GET, "/api/insumos/**")
                    .hasAnyRole("ADM", "JEF")
                .requestMatchers("/api/insumos/**")
                    .hasRole("JEF")
                .requestMatchers("/api/existencias-movil/**")
                    .hasRole("JEF")

                // ── Equipos médicos ───────────────────────────────────────
                .requestMatchers("/api/equipos-medicos/**")
                    .hasAnyRole("ADM", "JEF")
                .requestMatchers(HttpMethod.GET, "/api/equipos/disponibles")
                    .hasAnyRole("ADM", "JEF")
                .requestMatchers(HttpMethod.GET, "/api/equipos/asignados")
                    .hasAnyRole("ADM", "JEF")
                .requestMatchers(HttpMethod.POST, "/api/equipos/asignar")
                    .hasAnyRole("JEF", "ADM")
                .requestMatchers(HttpMethod.PUT, "/api/equipos/*/desasignar")
                    .hasAnyRole("JEF", "ADM")

                // ── Controles de móvil ────────────────────────────────────
                .requestMatchers(HttpMethod.GET, "/api/controles/mi-movil/plantilla")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/controles/mis")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.POST, "/api/controles")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/controles")
                    .hasAnyRole("JEF", "ADM", "DIR")
                .requestMatchers(HttpMethod.GET, "/api/controles/*")
                    .hasAnyRole("ENF", "JEF", "ADM", "DIR")

                // ── Guardias ──────────────────────────────────────────────
                .requestMatchers(HttpMethod.GET, "/api/guardias/panel-enfermeros").hasRole("JEF")
                .requestMatchers("/api/guardias/**").hasAnyRole("ENF", "JEF", "DES")

                // ── Notificaciones ────────────────────────────────────────
                .requestMatchers("/api/notificaciones/**").hasAnyRole("ENF", "JEF", "DES")

                // ── Incidentes ────────────────────────────────────────────
                .requestMatchers(HttpMethod.POST, "/api/incidentes").hasRole("DES")
                .requestMatchers(HttpMethod.PUT, "/api/incidentes/*").hasRole("DES")
                .requestMatchers(HttpMethod.GET, "/api/incidentes/guardias-disponibles")
                    .hasRole("DES")
                .requestMatchers(HttpMethod.GET, "/api/incidentes/seguimiento")
                    .hasRole("DES")
                .requestMatchers(HttpMethod.GET, "/api/incidentes/asignados")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/incidentes/atenciones-hoy")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.GET, "/api/incidentes")
                    .hasAnyRole("DIR", "ADM")
                .requestMatchers(HttpMethod.GET, "/api/incidentes/metricas-ugl")
                    .hasAnyRole("DIR", "ADM")
                // ── Tablero gerencial (solo lectura) ──
                // Asistente IA: solo DIR. Va antes de las reglas generales de /api/tablero (DIR y ADM).
                .requestMatchers(HttpMethod.POST, "/api/tablero/ia/chat")
                    .hasRole("DIR")
                .requestMatchers(HttpMethod.GET, "/api/tablero/**")
                    .hasAnyRole("DIR", "ADM")
                .requestMatchers(HttpMethod.POST, "/api/tablero/ia/resumen")
                    .hasAnyRole("DIR", "ADM")
                .requestMatchers(HttpMethod.PUT, "/api/incidentes/*/estado")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.PUT, "/api/incidentes/*/rechazar")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.PUT, "/api/incidentes/*/llegada")
                    .hasRole("ENF")
                .requestMatchers(HttpMethod.PUT, "/api/incidentes/*/reasignar")
                    .hasRole("DES")
                .requestMatchers(HttpMethod.GET, "/api/incidentes/pendientes-reasignacion")
                    .hasRole("DES")

                .anyRequest().authenticated()
            )
            .sessionManagement(s ->
                s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            // Sin token válido → 401 (el frontend redirige al login); sin permiso → 403.
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> escribirError(res, 401,
                    "Sesión inválida o vencida. Iniciá sesión nuevamente."))
                .accessDeniedHandler((req, res, ex) -> escribirError(res, 403,
                    "No tenés permisos para realizar esta acción")))
            .authenticationProvider(authenticationProvider())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private static void escribirError(HttpServletResponse res, int status, String mensaje) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"message\":\"" + mensaje + "\"}");
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        return source -> {
            UrlBasedCorsConfigurationSource src = new UrlBasedCorsConfigurationSource();
            src.registerCorsConfiguration("/**", config);
            return src.getCorsConfiguration(source);
        };
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return provider;
    }

    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}