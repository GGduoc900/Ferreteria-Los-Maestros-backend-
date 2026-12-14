package cl.ferreteria.notificaciones.dto;

/**
 * Respuesta del ADMIN a una consulta. Se envía por correo a quien escribió.
 *
 * @param asunto opcional; por defecto "Re: <asunto de la consulta>"
 * @param mensaje obligatorio, hasta 5000 caracteres
 * @param citarOriginal incluye el mensaje original al final del correo (por defecto sí)
 */
public record RespuestaRequest(String asunto, String mensaje, Boolean citarOriginal) {}
