package cl.ferreteria.notificaciones.dto;

/** { "estado": "RECIBIDA" | "LEIDA" | "RESPONDIDA" | "ARCHIVADA" } */
public record EstadoContactoRequest(String estado) {}
