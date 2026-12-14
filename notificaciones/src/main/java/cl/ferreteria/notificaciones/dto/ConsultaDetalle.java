package cl.ferreteria.notificaciones.dto;

import cl.ferreteria.notificaciones.model.RespuestaConsulta;

import java.util.List;

/** Consulta con el hilo de respuestas enviadas (más antiguas primero). */
public record ConsultaDetalle(ConsultaDto consulta, List<RespuestaConsulta> respuestas) {}
