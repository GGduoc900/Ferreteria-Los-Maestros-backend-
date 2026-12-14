package cl.ferreteria.ventas.dto;

import java.util.List;

/**
 * Cuerpo de POST /ventas.
 *
 * <pre>
 * {
 *   "items":   [{ "codigo": "MC001", "cantidad": 2 }],
 *   "cliente": { "nombre": "Ana Pérez", "telefono": "+56 9 1234 5678" },
 *   "entrega": { "tipo": "DESPACHO", "direccion": "Av. Siempre Viva 742", "comuna": "La Serena" },
 *   "notas":   "Tocar el timbre"
 * }
 * </pre>
 *
 * Nunca se envían precios: los pone inventario. Acepta la lista como "items" o, por compatibilidad
 * con la versión anterior, "productos". cliente y entrega son opcionales (por defecto: datos del
 * token y RETIRO en tienda).
 */
public record CrearVentaRequest(
        List<ItemRequest> items, List<ItemRequest> productos, DatosCliente cliente, DatosEntrega entrega, String notas) {

    public record DatosCliente(String nombre, String telefono) {}

    public record DatosEntrega(String tipo, String direccion, String comuna) {}
}
