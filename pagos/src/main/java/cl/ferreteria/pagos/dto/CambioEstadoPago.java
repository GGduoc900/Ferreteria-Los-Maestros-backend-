package cl.ferreteria.pagos.dto;

/** ADMIN confirma (APROBADO) o rechaza (RECHAZADO) un pago pendiente, con un motivo opcional. */
public record CambioEstadoPago(String estado, String motivo) {}
