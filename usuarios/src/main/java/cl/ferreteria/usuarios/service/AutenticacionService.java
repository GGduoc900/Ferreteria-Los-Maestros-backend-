package cl.ferreteria.usuarios.service;

import cl.ferreteria.usuarios.dto.InicioSesionRequest;
import cl.ferreteria.usuarios.dto.InicioSesionResponse;
import cl.ferreteria.usuarios.dto.MensajeResponse;
import cl.ferreteria.usuarios.dto.RegistroRequest;
import cl.ferreteria.usuarios.dto.VerificacionResponse;
import cl.ferreteria.usuarios.model.Rol;
import cl.ferreteria.usuarios.model.Usuario;
import cl.ferreteria.usuarios.repository.UsuarioRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AutenticacionService {
    private final UsuarioRepository repo;

    public AutenticacionService(UsuarioRepository repo) {
        this.repo = repo;
    }

    /** Quien se registra siempre queda como CLIENTE. La contraseña aún no se almacena. */
    @Transactional
    public Usuario registrar(RegistroRequest request) {
        Usuario u = new Usuario();
        u.setNombre(request.nombre());
        u.setCorreo(request.correo());
        u.setTelefono(request.telefono());
        u.setRol(Rol.CLIENTE);
        u.setActivo(true);
        return repo.save(u);
    }

    /** Pendiente: validar credenciales y emitir un JWT real. */
    public InicioSesionResponse iniciarSesion(InicioSesionRequest request) {
        if (request.correo() == null) throw new IllegalArgumentException("Falta el campo correo");
        return new InicioSesionResponse(
                "Inicio de sesión correcto",
                "Bearer",
                "CONFIGURAR_JWT_EN_PRODUCCION",
                new InicioSesionResponse.UsuarioResumen(request.correo(), Rol.CLIENTE.name()));
    }

    public MensajeResponse perfil() {
        return new MensajeResponse("Perfil autenticado");
    }

    public VerificacionResponse verificar() {
        return new VerificacionResponse(true);
    }

    public MensajeResponse cerrarSesion() {
        return new MensajeResponse("Sesión cerrada correctamente");
    }
}
