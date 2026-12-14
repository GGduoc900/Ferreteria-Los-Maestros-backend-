package cl.ferreteria.ventas.model;

/**
 * Ciclo de vida del pedido.
 *
 * <pre>
 * PENDIENTE_PAGO ─(pago aprobado)→ PAGADA → EN_PREPARACION → LISTA_PARA_RETIRO → ENTREGADA   (retiro)
 *                                                          → EN_CAMINO         → ENTREGADA   (despacho)
 * Cualquiera salvo ENTREGADA → ANULADA (devuelve el stock)
 * </pre>
 */
public enum EstadoVenta {
    PENDIENTE_PAGO,
    PAGADA,
    EN_PREPARACION,
    LISTA_PARA_RETIRO,
    EN_CAMINO,
    ENTREGADA,
    ANULADA
}
