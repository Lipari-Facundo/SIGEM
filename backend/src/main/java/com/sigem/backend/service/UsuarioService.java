package com.sigem.backend.service;

import com.sigem.backend.dto.UsuarioDTO;
import com.sigem.backend.exception.ResourceConflictException;
import com.sigem.backend.model.Usuario;
import com.sigem.backend.repository.UsuarioRepository;
import com.sigem.backend.repository.MovimientoEquipoRepository;
import com.sigem.backend.repository.MantenimientoEquipoRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import com.sigem.backend.model.Rol;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UsuarioService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final MovimientoEquipoRepository movimientoEquipoRepository;
    private final MantenimientoEquipoRepository mantenimientoEquipoRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public UsuarioService(UsuarioRepository usuarioRepository, PasswordEncoder passwordEncoder,
                          MovimientoEquipoRepository movimientoEquipoRepository,
                          MantenimientoEquipoRepository mantenimientoEquipoRepository) {
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.movimientoEquipoRepository = movimientoEquipoRepository;
        this.mantenimientoEquipoRepository = mantenimientoEquipoRepository;
    }

    // Requerido por Spring Security — carga el usuario por username
    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + username));
    }

    /** Usuario recién creado (o con credenciales regeneradas) y su contraseña temporal en texto plano, para enviarla por mail. */
    public record UsuarioConCredenciales(Usuario usuario, String passwordTemporal) { }

    private static final java.security.SecureRandom ALEATORIO = new java.security.SecureRandom();
    // Sin caracteres que se confunden al leer (0/O, 1/l/I).
    private static final String MAYUSCULAS = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String MINUSCULAS = "abcdefghijkmnopqrstuvwxyz";
    private static final String DIGITOS = "23456789";

    /** Contraseña temporal de 12 caracteres que cumple la política (mayúscula, minúscula y número). */
    public static String generarPasswordTemporal() {
        String todos = MAYUSCULAS + MINUSCULAS + DIGITOS;
        java.util.List<Character> caracteres = new java.util.ArrayList<>();
        caracteres.add(MAYUSCULAS.charAt(ALEATORIO.nextInt(MAYUSCULAS.length())));
        caracteres.add(MINUSCULAS.charAt(ALEATORIO.nextInt(MINUSCULAS.length())));
        caracteres.add(DIGITOS.charAt(ALEATORIO.nextInt(DIGITOS.length())));
        while (caracteres.size() < 12) {
            caracteres.add(todos.charAt(ALEATORIO.nextInt(todos.length())));
        }
        java.util.Collections.shuffle(caracteres, ALEATORIO);
        StringBuilder password = new StringBuilder();
        caracteres.forEach(password::append);
        return password.toString();
    }

    /**
     * Alta de usuario. La contraseña no la elige el administrador: se genera una temporal, se envía
     * por mail y el usuario debe cambiarla en el primer ingreso.
     */
    @Transactional
    public UsuarioConCredenciales crear(UsuarioDTO dto) {
        if (!tieneTexto(dto.getUsername())) throw new IllegalArgumentException("El nombre de usuario es obligatorio");
        if (!tieneTexto(dto.getEmail())) throw new IllegalArgumentException("El email es obligatorio: ahí se envía la contraseña temporal");
        if (!tieneTexto(dto.getDni())) throw new IllegalArgumentException("El DNI es obligatorio");
        if (dto.getRol() == null) throw new IllegalArgumentException("El rol es obligatorio");
        if (usuarioRepository.existsByUsername(dto.getUsername())) {
            throw new ResourceConflictException("El username ya está en uso");
        }
        if (usuarioRepository.existsByEmail(dto.getEmail())) {
            throw new ResourceConflictException("El email ya está en uso");
        }
        if (usuarioRepository.existsByDni(dto.getDni())) {
            throw new ResourceConflictException("Ya existe un usuario con ese DNI");
        }
        String passwordTemporal = generarPasswordTemporal();

        Usuario usuario = new Usuario();
        usuario.setUsername(dto.getUsername());
        usuario.setPassword(passwordEncoder.encode(passwordTemporal));
        usuario.setDebeCambiarPassword(true);
        usuario.setNombre(dto.getNombre());
        usuario.setApellido(dto.getApellido());
        usuario.setDni(dto.getDni());
        usuario.setEmail(dto.getEmail());
        usuario.setTelefono(dto.getTelefono());
        usuario.setFechaNacimiento(dto.getFechaNacimiento());
        usuario.setDomicilio(dto.getDomicilio());
        usuario.setFotoPerfil(dto.getFotoPerfil());
        usuario.setRol(dto.getRol());
        usuario.setDisponible(dto.getDisponible() == null || dto.getDisponible());
        usuario.setActivo(true);

        return new UsuarioConCredenciales(usuarioRepository.save(usuario), passwordTemporal);
    }

    /** Genera una nueva contraseña temporal (para reenviar credenciales) y vuelve a exigir el cambio. */
    @org.springframework.transaction.annotation.Transactional
    public UsuarioConCredenciales regenerarCredenciales(Long id) {
        Usuario usuario = buscarPorId(id);
        String passwordTemporal = generarPasswordTemporal();
        usuario.setPassword(passwordEncoder.encode(passwordTemporal));
        usuario.setDebeCambiarPassword(true);
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);
        return new UsuarioConCredenciales(usuarioRepository.save(usuario), passwordTemporal);
    }

    /** Cambio de contraseña del propio usuario (obligatorio en el primer ingreso). */
    @org.springframework.transaction.annotation.Transactional
    public Usuario cambiarPassword(Long id, String passwordActual, String passwordNueva) {
        Usuario usuario = buscarPorId(id);
        if (passwordActual == null || !passwordEncoder.matches(passwordActual, usuario.getPassword())) {
            throw new IllegalArgumentException("La contraseña actual no es correcta");
        }
        if (passwordNueva == null || !passwordNueva.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$")) {
            throw new IllegalArgumentException("La contraseña nueva debe tener al menos 8 caracteres, una mayúscula, una minúscula y un número.");
        }
        if (passwordNueva.equals(passwordActual)) {
            throw new IllegalArgumentException("La contraseña nueva tiene que ser distinta de la actual");
        }
        usuario.setPassword(passwordEncoder.encode(passwordNueva));
        usuario.setDebeCambiarPassword(false);
        return usuarioRepository.save(usuario);
    }

    // Buscar por ID
    public Usuario buscarPorId(Long id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado con id: " + id));
    }

    // Modificar usuario (solo ADM). Solo se actualizan los campos enviados: lo que llega null se conserva.
    @Transactional
    public Usuario modificar(Long id, UsuarioDTO dto) {
        Usuario usuario = buscarPorId(id);
        if (tieneTexto(dto.getEmail()) && !dto.getEmail().equalsIgnoreCase(usuario.getEmail())
                && usuarioRepository.existsByEmail(dto.getEmail())) {
            throw new ResourceConflictException("El email ya está en uso");
        }
        if (tieneTexto(dto.getDni()) && !dto.getDni().equals(usuario.getDni())
                && usuarioRepository.existsByDni(dto.getDni())) {
            throw new ResourceConflictException("Ya existe un usuario con ese DNI");
        }
        if (tieneTexto(dto.getEmail())) usuario.setEmail(dto.getEmail().trim());
        if (tieneTexto(dto.getDni())) usuario.setDni(dto.getDni().trim());
        if (dto.getRol() != null) usuario.setRol(dto.getRol());
        if (dto.getDisponible() != null) usuario.setDisponible(dto.getDisponible());
        aplicarDatosPersonales(usuario, dto);
        // Una contraseña que escribe el administrador la conoce él: el usuario debe cambiarla al ingresar.
        if (tieneTexto(dto.getPassword())) usuario.setDebeCambiarPassword(true);
        return usuarioRepository.save(usuario);
    }

    // Cambiar estado activo/inactivo de un usuario
    @Transactional
    public Usuario cambiarEstado(Long id, Boolean activo) {
        if (activo == null) {
            throw new IllegalArgumentException("Indicá si el usuario queda activo o inactivo");
        }
        Usuario usuario = buscarPorId(id);
        if (usuario.getRol() == Rol.ADM && !activo) {
            throw new RuntimeException("No se puede desactivar un usuario administrador");
        }
        usuario.setActivo(activo);
        Usuario updated = usuarioRepository.save(usuario);
        usuarioRepository.flush();
        entityManager.clear();
        return updated;
    }

    /** Resultado de "Eliminar": se borra solo si no tiene historial; si no, se da de baja. */
    public enum ResultadoBaja { ELIMINADO, DESACTIVADO }

    // Eliminar usuario: borrado físico solo sin historial; con historial, baja lógica (activo = false)
    @Transactional
    public ResultadoBaja eliminar(Long id) {
        Usuario usuario = buscarPorId(id);
        if (usuario.getRol() == Rol.ADM) {
            throw new ResourceConflictException("No se puede eliminar un usuario administrador");
        }
        if (usuarioRepository.tieneTrabajoEnCurso(id)) {
            throw new ResourceConflictException("El usuario tiene una guardia activa o incidentes en curso: "
                    + "finalizá la guardia y reasigná o cerrá sus incidentes antes de darlo de baja");
        }
        if (usuarioRepository.tieneHistorial(id)) {
            usuario.setActivo(false);
            usuarioRepository.save(usuario);
            return ResultadoBaja.DESACTIVADO;
        }
        usuarioRepository.delete(usuario);
        usuarioRepository.flush();
        if (entityManager != null) {
            entityManager.clear();
        }
        return ResultadoBaja.ELIMINADO;
    }

    public List<Usuario> listarTodos() {
        return listarTodos(null);
    }

    public List<Usuario> listarTodos(String filtro) {
        entityManager.clear();
        if (filtro == null || filtro.isBlank()) {
            return usuarioRepository.findAll();
        }
        return usuarioRepository.findByNombreContainingIgnoreCaseOrApellidoContainingIgnoreCaseOrDniContaining(filtro, filtro, filtro);
    }

    /** Reglas de fortaleza compartidas con la recuperación de contraseña. */
    static void validarPassword(String password) {
        if (password == null || password.isBlank()) {
            throw new RuntimeException("La contraseña es obligatoria");
        }
        if (!password.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$")) {
            throw new RuntimeException("La contraseña debe tener al menos 8 caracteres, una mayúscula, una minúscula y un número.");
        }
    }

    // Obtener usuario actual desde el contexto de seguridad
    public Usuario obtenerUsuarioActual(Authentication authentication) {
        String username = authentication.getName();
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Usuario autenticado no encontrado"));
    }

    // Perfil propio (/usuarios/me): solo datos personales y contraseña; nunca email, DNI, rol ni estado.
    @Transactional
    public Usuario modificarPerfil(Long id, UsuarioDTO dto) {
        Usuario usuario = buscarPorId(id);
        aplicarDatosPersonales(usuario, dto);
        return usuarioRepository.save(usuario);
    }

    private void aplicarDatosPersonales(Usuario usuario, UsuarioDTO dto) {
        if (tieneTexto(dto.getNombre())) usuario.setNombre(dto.getNombre().trim());
        if (tieneTexto(dto.getApellido())) usuario.setApellido(dto.getApellido().trim());
        if (dto.getTelefono() != null) usuario.setTelefono(dto.getTelefono().trim());
        if (dto.getFechaNacimiento() != null) usuario.setFechaNacimiento(dto.getFechaNacimiento());
        if (dto.getDomicilio() != null) usuario.setDomicilio(dto.getDomicilio().trim());
        if (dto.getFotoPerfil() != null) usuario.setFotoPerfil(dto.getFotoPerfil());
        if (tieneTexto(dto.getPassword())) {
            validarPassword(dto.getPassword());
            usuario.setPassword(passwordEncoder.encode(dto.getPassword()));
            usuario.setDebeCambiarPassword(false);
        }
    }

    private static boolean tieneTexto(String valor) {
        return valor != null && !valor.isBlank();
    }
}
