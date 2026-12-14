package cl.ferreteria.usuarios.dto;

/** ADMIN cambia el rol (CLIENTE/ADMIN) y/o activa o desactiva una cuenta. Los campos nulos no cambian. */
public record CambioUsuarioRequest(String rol, Boolean activo) {}
