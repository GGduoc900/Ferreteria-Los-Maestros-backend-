package cl.ferreteria.pagos.dto;

/**
 * Cuerpo de POST /pagos.
 *
 * <pre>
 * { "idVenta": 1, "metodo": "TARJETA_CREDITO", "monto": 15990,
 *   "tarjeta": { "ultimos4": "4242", "marca": "Visa", "cuotas": 3 } }
 * </pre>
 *
 * La pasarela es simulada: el frontend NUNCA envía el número completo ni el CVV, solo los últimos
 * 4 dígitos y la marca. Con una pasarela real (Webpay, Mercado Pago) esos datos los captura ella.
 */
public record PagoRequest(Long idVenta, String metodo, Integer monto, String referencia, DatosTarjeta tarjeta) {
    public record DatosTarjeta(String ultimos4, String marca, Integer cuotas) {}
}
