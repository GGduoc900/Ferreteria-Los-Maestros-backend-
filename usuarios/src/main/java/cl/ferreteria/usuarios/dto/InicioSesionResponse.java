package cl.ferreteria.usuarios.dto;

public record InicioSesionResponse(String mensaje, String tipo, String token, UsuarioResumen usuario) {
    public record UsuarioResumen(String correo, String rol) {}
}
