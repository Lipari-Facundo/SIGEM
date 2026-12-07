package com.sigem.backend.security;

import com.sigem.backend.model.Usuario;
import io.jsonwebtoken.JwtException;
import org.springframework.context.annotation.Lazy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String RUTA_CAMBIO_PASSWORD = "/api/auth/cambiar-password";

    /** Ruta pedida sin el context path (getServletPath depende del mapeo del servlet). */
    private static String ruta(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private final JwtUtil jwtUtil;
    private final UserDetailsService userDetailsService;

    public JwtAuthFilter(
            JwtUtil jwtUtil,
            @Lazy UserDetailsService userDetailsService) {

        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
    }

    /**
     * No aplicar el filtro JWT a los endpoints de autenticación.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String ruta = ruta(request);
        return ruta.startsWith("/api/auth") && !ruta.equals(RUTA_CAMBIO_PASSWORD);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");

        // No hay token → continuar
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        try {

            final String token = authHeader.substring(7);
            final String username = jwtUtil.extractUsername(token);

            if (username != null &&
                SecurityContextHolder.getContext().getAuthentication() == null) {

                UserDetails userDetails =
                        userDetailsService.loadUserByUsername(username);

                // Usuario desactivado: no se autentica (→ 401 desde el entry point).
                // El bloqueo por intentos fallidos solo frena logins nuevos, no corta sesiones abiertas.
                if (userDetails.isEnabled() && jwtUtil.validateToken(token, userDetails)) {

                    UsernamePasswordAuthenticationToken authToken =
                            new UsernamePasswordAuthenticationToken(
                                    userDetails,
                                    null,
                                    userDetails.getAuthorities());

                    authToken.setDetails(
                            new WebAuthenticationDetailsSource()
                                    .buildDetails(request));

                    SecurityContextHolder.getContext()
                            .setAuthentication(authToken);

                    // Contraseña temporal: hasta cambiarla solo puede usar el endpoint de cambio.
                    if (userDetails instanceof Usuario usuario && usuario.isDebeCambiarPassword()
                            && !RUTA_CAMBIO_PASSWORD.equals(ruta(request))) {
                        SecurityContextHolder.clearContext();
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.setContentType("application/json;charset=UTF-8");
                        response.getWriter().write(
                                "{\"message\":\"Tenés que cambiar la contraseña temporal antes de usar el sistema\",\"debeCambiarPassword\":true}");
                        return;
                    }
                }
            }

        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException e) {

            // Token vencido, alterado o inválido, o usuario que ya no existe.
            // No autenticamos al usuario y continuamos.
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}