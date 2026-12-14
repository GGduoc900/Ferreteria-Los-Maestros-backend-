package cl.ferreteria.notificaciones.dto;

/** Correo que piden enviar otros microservicios (ventas, pagos) o el ADMIN. Texto plano; se envía también en HTML. */
public record CorreoRequest(String para, String asunto, String mensaje) {}
