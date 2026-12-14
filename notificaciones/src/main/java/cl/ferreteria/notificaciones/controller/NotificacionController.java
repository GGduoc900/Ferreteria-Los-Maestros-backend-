package cl.ferreteria.notificaciones.controller;

import cl.ferreteria.notificaciones.dto.AlertaStockRequest;
import cl.ferreteria.notificaciones.dto.AlertaStockResponse;
import cl.ferreteria.notificaciones.dto.ConsultaDetalle;
import cl.ferreteria.notificaciones.dto.ConsultaDto;
import cl.ferreteria.notificaciones.dto.ContactoRequest;
import cl.ferreteria.notificaciones.dto.ContactoResponse;
import cl.ferreteria.notificaciones.dto.CorreoRequest;
import cl.ferreteria.notificaciones.dto.EstadoContactoRequest;
import cl.ferreteria.notificaciones.dto.RespuestaRequest;
import cl.ferreteria.notificaciones.dto.ResumenBandeja;
import cl.ferreteria.notificaciones.model.Notificacion;
import cl.ferreteria.notificaciones.service.NotificacionService;
import cl.ferreteria.shared.seguridad.UsuarioActual;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Tag(name = "Contacto y notificaciones")
public class NotificacionController {
    private final NotificacionService service;

    public NotificacionController(NotificacionService service) {
        this.service = service;
    }

    // ------------------------------------------------------------------ público

    @PostMapping("/contacto")
    @Operation(summary = "Enviar el formulario de contacto { nombre, correo, telefono?, asunto?, mensaje } (público)")
    public ResponseEntity<ContactoResponse> contacto(@RequestBody ContactoRequest body) {
        Notificacion consulta = service.registrarContacto(body);
        return ResponseEntity.status(201).body(new ContactoResponse("Consulta recibida", consulta));
    }

    // ------------------------------------------------------------------ bandeja del ADMIN

    @GetMapping("/contacto")
    @Operation(summary = "Bandeja de mensajes (ADMIN). ?estado=RECIBIDA|LEIDA|RESPONDIDA|ARCHIVADA|TODAS &q=texto")
    public List<ConsultaDto> contactos(@RequestParam(required = false) String estado, @RequestParam(required = false) String q) {
        return service.listarContactos(estado, q);
    }

    @GetMapping("/contacto/resumen")
    @Operation(summary = "Contadores de la bandeja: sin leer, respondidas... (ADMIN)")
    public ResumenBandeja resumen() {
        return service.resumen();
    }

    @GetMapping("/contacto/{id}")
    @Operation(summary = "Consulta con su hilo de respuestas (ADMIN)")
    public ConsultaDetalle detalle(@PathVariable Long id) {
        return service.detalle(id);
    }

    @PutMapping("/contacto/{id}")
    @Operation(summary = "Cambiar estado { estado: RECIBIDA|LEIDA|RESPONDIDA|ARCHIVADA } (ADMIN)")
    public ConsultaDetalle marcar(@PathVariable Long id, @RequestBody EstadoContactoRequest body) {
        return service.marcarContacto(id, body.estado());
    }

    @PostMapping("/contacto/{id}/respuestas")
    @Operation(
            summary = "Responder por correo a quien escribió { mensaje, asunto?, citarOriginal? } (ADMIN)",
            description = "Envía el correo y lo agrega al hilo. 503 si el servidor SMTP falla (queda registrado como FALLIDA).")
    public ResponseEntity<ConsultaDetalle> responder(
            @PathVariable Long id, @RequestBody RespuestaRequest body, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.status(201).body(service.responder(id, body, UsuarioActual.de(jwt)));
    }

    // ------------------------------------------------------------------ correos del sistema

    @PostMapping("/notificaciones/correo")
    @Operation(summary = "Enviar un correo { para, asunto, mensaje } — uso interno (SERVICIO) o ADMIN")
    public ResponseEntity<Notificacion> correo(@RequestBody CorreoRequest body) {
        return ResponseEntity.status(201).body(service.enviarCorreo(body));
    }

    @GetMapping("/notificaciones")
    @Operation(summary = "Historial de correos y consultas (ADMIN)")
    public List<Notificacion> notificaciones() {
        return service.listar();
    }

    @PostMapping("/notificaciones/alerta-stock")
    @Operation(summary = "Alerta de stock bajo — uso interno")
    public ResponseEntity<AlertaStockResponse> alertaStock(@RequestBody AlertaStockRequest body) {
        return ResponseEntity.status(201).body(service.alertaStock(body));
    }
}
