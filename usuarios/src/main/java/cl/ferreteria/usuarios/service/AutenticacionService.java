package cl.ferreteria.usuarios.service;

import cl.ferreteria.shared.seguridad.GeneradorTokens;
import cl.ferreteria.shared.seguridad.GeneradorTokens.TokenEmitido;
import cl.ferreteria.usuarios.dto.CambioUsuarioRequest;
import cl.ferreteria.usuarios.dto.InicioSesionRequest;
import cl.ferreteria.usuarios.dto.InicioSesionResponse;
import cl.ferreteria.usuarios.dto.RegistroRequest;
import cl.ferreteria.usuarios.dto.UsuarioDto;
import cl.ferreteria.usuarios.model.Rol;
import cl.ferreteria.usuarios.model.Usuario;
import cl.ferreteria.usuarios.repository.UsuarioRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;

/**
 * Registro, inicio de sesión y administración de cuentas.
 *
 * <ul>
 *   <li>Las contraseñas se guardan con BCrypt; nunca en texto plano ni en las respuestas.
 *   <li>Quien se registra siempre queda como CLIENTE. Solo un ADMIN puede cambiar roles.
 *   <li>Al iniciar sesión se emite un JWT (HS256) con los claims {@code sub} (correo), {@code rol},
 *       {@code id} y {@code nombre}. Los demás microservicios lo validan con la misma clave.
 *   <li>Mismas reglas que el formulario de React: correo válido, contraseña de 8+ caracteres con
 *       letras y números.
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class AutenticacionService {
    private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final String CREDENCIALES_INVALIDAS = "Correo o contraseña incorrectos";

    private final UsuarioRepository repo;
    private final GeneradorTokens tokens;
    private final Duration duracion;
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    public AutenticacionService(
            UsuarioRepository repo, GeneradorTokens tokens, @Value("${jwt.duracion-minutos:120}") long minutos) {
        this.repo = repo;
        this.tokens = tokens;
        this.duracion = Duration.ofMinutes(minutos);
    }

    @Transactional
    public UsuarioDto registrar(RegistroRequest r) {
        String nombre = texto(r.nombre());
        String correo = texto(r.correo()).toLowerCase(Locale.ROOT);
        String telefono = texto(r.telefono());
        String contrasena = r.contrasena() == null ? "" : r.contrasena();

        if (nombre.isEmpty()) throw new IllegalArgumentException("El nombre es obligatorio");
        if (nombre.length() > 100) throw new IllegalArgumentException("El nombre no puede superar los 100 caracteres");
        if (correo.isEmpty()) throw new IllegalArgumentException("El correo es obligatorio");
        if (correo.length() > 120 || !CORREO.matcher(correo).matches()) throw new IllegalArgumentException("Ingresa un correo válido");
        if (telefono.length() > 20) throw new IllegalArgumentException("El teléfono no puede superar los 20 caracteres");
        if (contrasena.length() < 8 || !contrasena.matches(".*[A-Za-z].*") || !contrasena.matches(".*\\d.*")) {
            throw new IllegalArgumentException("La contraseña debe tener mínimo 8 caracteres, con letras y números");
        }
        if (contrasena.length() > 72) throw new IllegalArgumentException("La contraseña no puede superar los 72 caracteres");
        if (repo.existsByCorreoIgnoreCase(correo)) throw new IllegalStateException("Ya existe una cuenta con ese correo");

        Usuario u = new Usuario();
        u.setNombre(nombre);
        u.setCorreo(correo);
        u.setTelefono(telefono.isEmpty() ? null : telefono);
        u.setContrasena(encoder.encode(contrasena));
        u.setRol(Rol.CLIENTE);
        u.setActivo(true);
        u.setFechaRegistro(Instant.now());
        return UsuarioDto.de(repo.save(u));
    }

    public InicioSesionResponse iniciarSesion(InicioSesionRequest r) {
        String correo = texto(r.correo()).toLowerCase(Locale.ROOT);
        if (correo.isEmpty() || r.contrasena() == null || r.contrasena().isEmpty()) {
            throw new IllegalArgumentException("Ingresa tu correo y contraseña");
        }
        // Mismo mensaje si el correo no existe o la clave es incorrecta: no se revela qué cuentas existen
        Usuario u =
                repo.findByCorreoIgnoreCase(correo)
                        .filter(x -> encoder.matches(r.contrasena(), x.getContrasena()))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, CREDENCIALES_INVALIDAS));
        if (!u.isActivo()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tu cuenta está desactivada. Contáctanos.");

        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("id", u.getId());
        claims.put("nombre", u.getNombre());
        TokenEmitido token = tokens.generar(u.getCorreo(), u.getRol().name(), claims, duracion);
        return new InicioSesionResponse("Inicio de sesión correcto", "Bearer", token.valor(), token.expiraEn(), UsuarioDto.de(u));
    }

    /** Perfil del dueño del token (el correo viene del claim sub ya validado). */
    public UsuarioDto perfil(String correo) {
        return repo.findByCorreoIgnoreCase(correo)
                .map(UsuarioDto::de)
                .orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));
    }

    // ------------------------------------------------------------------ administración (ADMIN)

    public List<UsuarioDto> listar() {
        return repo.findAllByOrderByIdAsc().stream().map(UsuarioDto::de).toList();
    }

    @Transactional
    public UsuarioDto cambiar(Long id, CambioUsuarioRequest r, String correoAdmin) {
        Usuario u = repo.findById(id).orElseThrow(() -> new NoSuchElementException("Usuario no encontrado"));
        boolean esElMismo = u.getCorreo().equalsIgnoreCase(correoAdmin);
        if (r.rol() != null) {
            Rol nuevo;
            try {
                nuevo = Rol.valueOf(r.rol().trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Rol no válido: usa CLIENTE o ADMIN");
            }
            if (esElMismo && nuevo != Rol.ADMIN) throw new IllegalStateException("No puedes quitarte tu propio rol de ADMIN");
            u.setRol(nuevo);
        }
        if (r.activo() != null) {
            if (esElMismo && !r.activo()) throw new IllegalStateException("No puedes desactivar tu propia cuenta");
            u.setActivo(r.activo());
        }
        return UsuarioDto.de(repo.save(u));
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }
}
