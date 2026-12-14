package cl.ferreteria.usuarios.dto;

import java.time.Instant;

/** Respuesta de POST /autenticacion/inicio-sesion. El frontend guarda el token y lo envía como Bearer. */
public record InicioSesionResponse(String mensaje, String tipo, String token, Instant expiraEn, UsuarioDto usuario) {}
