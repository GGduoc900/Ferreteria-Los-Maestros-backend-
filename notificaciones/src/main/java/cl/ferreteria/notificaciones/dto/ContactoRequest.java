package cl.ferreteria.notificaciones.dto;

/** Formulario de contacto público. El correo es obligatorio para poder responder. */
public record ContactoRequest(String nombre, String correo, String telefono, String asunto, String mensaje) {}
