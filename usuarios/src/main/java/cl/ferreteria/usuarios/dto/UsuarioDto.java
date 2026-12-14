package cl.ferreteria.usuarios.dto;

import cl.ferreteria.usuarios.model.Usuario;

import java.time.Instant;

/** Datos públicos de un usuario (sin la contraseña). */
public record UsuarioDto(
        Long id, String nombre, String correo, String telefono, String rol, boolean activo, Instant fechaRegistro) {

    public static UsuarioDto de(Usuario u) {
        return new UsuarioDto(
                u.getId(), u.getNombre(), u.getCorreo(), u.getTelefono(), u.getRol().name(), u.isActivo(), u.getFechaRegistro());
    }
}
