package cl.ferreteria.notificaciones.model;

/** Resultado de enviar un correo. */
public enum EstadoEnvio {
    /** Entregado al servidor SMTP. */
    ENVIADA,
    /** SMTP no configurado: se guardó y se escribió en el log, pero no salió a internet. */
    SIMULADA,
    /** El servidor SMTP rechazó o no respondió (ver errorEnvio). */
    FALLIDA
}
