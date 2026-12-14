package cl.ferreteria.pagos.dto;

/**
 * @param enLinea true si el cliente puede elegirlo en el sitio; false = solo lo registra el ADMIN en caja
 * @param inmediato true si se aprueba al instante; false = queda PENDIENTE hasta que el ADMIN lo confirme
 */
public record MetodoPagoDto(String codigo, String nombre, String descripcion, boolean enLinea, boolean inmediato) {}
