package cl.ferreteria.ventas.controller;

import cl.ferreteria.shared.seguridad.UsuarioActual;
import cl.ferreteria.ventas.dto.AnularRequest;
import cl.ferreteria.ventas.dto.CambioEstadoRequest;
import cl.ferreteria.ventas.dto.CrearVentaRequest;
import cl.ferreteria.ventas.dto.OpcionesEntrega;
import cl.ferreteria.ventas.dto.ResumenVentas;
import cl.ferreteria.ventas.model.Venta;
import cl.ferreteria.ventas.service.VentaService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ventas")
@Tag(name = "Ventas", description = "Pedidos de la tienda: crear, seguir su estado y anular")
public class VentaController {
    private final VentaService service;

    public VentaController(VentaService service) {
        this.service = service;
    }

    @GetMapping("/opciones-entrega")
    @Operation(summary = "Costo de despacho, monto para despacho gratis y comunas (público)")
    public OpcionesEntrega opcionesEntrega() {
        return service.opcionesEntrega();
    }

    @PostMapping
    @Operation(summary = "Crear pedido { items: [{ codigo, cantidad }], cliente?, entrega?, notas? }. Reserva el stock")
    public ResponseEntity<Venta> crear(@RequestBody CrearVentaRequest body, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(201).body(service.crear(body, UsuarioActual.de(jwt)));
    }

    @GetMapping
    @Operation(summary = "Pedidos: CLIENTE ve los suyos, ADMIN todos. Filtro opcional ?estado=PAGADA")
    public List<Venta> listar(@RequestParam(required = false) String estado, @AuthenticationPrincipal Jwt jwt) {
        return service.listar(UsuarioActual.de(jwt), estado);
    }

    @GetMapping("/resumen")
    @Operation(summary = "Cantidad de pedidos por estado y por atender (ADMIN)")
    public ResumenVentas resumen() {
        return service.resumen();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalle del pedido con su historial de estados")
    public Venta obtener(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.obtener(id, UsuarioActual.de(jwt));
    }

    @PutMapping("/{id}/estado")
    @Operation(summary = "Avanzar el pedido { estado, motivo? } (ADMIN; PAGADA solo la marca el servicio de pagos)")
    public Venta cambiarEstado(
            @PathVariable Long id, @RequestBody CambioEstadoRequest body, @AuthenticationPrincipal Jwt jwt) {
        return service.cambiarEstado(id, body.estado(), body.motivo(), UsuarioActual.de(jwt));
    }

    @PostMapping("/{id}/anular")
    @Operation(summary = "Anular pedido y devolver el stock (CLIENTE: solo si no está pagado)")
    public Venta anular(
            @PathVariable Long id, @RequestBody(required = false) AnularRequest body, @AuthenticationPrincipal Jwt jwt) {
        return service.anular(id, body == null ? null : body.motivo(), UsuarioActual.de(jwt));
    }

    @GetMapping("/{id}/comprobante")
    @Operation(summary = "Comprobante (datos de la venta)")
    public Venta comprobante(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return service.comprobante(id, UsuarioActual.de(jwt));
    }
}
