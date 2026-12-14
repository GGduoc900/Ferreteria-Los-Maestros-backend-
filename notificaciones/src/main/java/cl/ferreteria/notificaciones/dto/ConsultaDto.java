package cl.ferreteria.notificaciones.dto;

import cl.ferreteria.notificaciones.model.Notificacion;

import java.time.Instant;

/** Fila de la bandeja de entrada del ADMIN. */
public record ConsultaDto(
        Long id,
        String nombre,
        String correo,
        String telefono,
        String asunto,
        String mensaje,
        String estado,
        Instant fecha,
        Instant fechaActualizacion,
        int totalRespuestas,
        Instant ultimaRespuesta) {

    public static ConsultaDto de(Notificacion n, int totalRespuestas, Instant ultimaRespuesta) {
        return new ConsultaDto(
                n.getId(), n.getNombre(), n.getCorreo(), n.getTelefono(), n.getAsunto(), n.getMensaje(), n.getEstado(),
                n.getFecha(), n.getFechaActualizacion(), totalRespuestas, ultimaRespuesta);
    }
}
