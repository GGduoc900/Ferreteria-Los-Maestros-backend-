package cl.ferreteria.ventas.dto;

import java.util.List;

/** Reglas de entrega vigentes (GET /ventas/opciones-entrega, público) para que el frontend las muestre. */
public record OpcionesEntrega(int costoDespacho, int despachoGratisDesde, List<String> comunasDespacho) {}
