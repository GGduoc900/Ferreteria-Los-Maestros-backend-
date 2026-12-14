package cl.ferreteria.ventas.dto;

import java.util.Map;

/** Conteo de pedidos por estado y los que requieren acción del ADMIN (por pagar/preparar/entregar). */
public record ResumenVentas(long total, long porAtender, Map<String, Long> porEstado) {}
