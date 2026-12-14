package cl.ferreteria.ventas.dto;

/** { "estado": "EN_PREPARACION", "motivo": "opcional, queda en el historial y en el correo" } */
public record CambioEstadoRequest(String estado, String motivo) {}
