package cl.ferreteria.notificaciones.dto;

/** Contadores para el menú del ADMIN ("Mensajes (3)"). */
public record ResumenBandeja(long total, long sinLeer, long leidas, long respondidas, long archivadas, boolean correoReal) {}
