package cl.ferreteria.notificaciones.service;

import cl.ferreteria.notificaciones.dto.AlertaStockRequest;
import cl.ferreteria.notificaciones.dto.AlertaStockResponse;
import cl.ferreteria.notificaciones.dto.ConsultaDetalle;
import cl.ferreteria.notificaciones.dto.ConsultaDto;
import cl.ferreteria.notificaciones.dto.ContactoRequest;
import cl.ferreteria.notificaciones.dto.CorreoRequest;
import cl.ferreteria.notificaciones.dto.RespuestaRequest;
import cl.ferreteria.notificaciones.dto.ResumenBandeja;
import cl.ferreteria.notificaciones.model.EstadoEnvio;
import cl.ferreteria.notificaciones.model.Notificacion;
import cl.ferreteria.notificaciones.model.RespuestaConsulta;
import cl.ferreteria.notificaciones.model.TipoNotificacion;
import cl.ferreteria.notificaciones.repository.NotificacionRepository;
import cl.ferreteria.notificaciones.repository.RespuestaConsultaRepository;
import cl.ferreteria.shared.seguridad.UsuarioActual;
import cl.ferreteria.shared.web.DespuesDeConfirmar;
import cl.ferreteria.shared.web.ServicioNoDisponibleException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Formulario de contacto (público), bandeja de mensajes del ADMIN con respuesta por correo e
 * historial de correos enviados por el sistema.
 *
 * <p>Ciclo de una consulta: RECIBIDA (nueva) → LEIDA (el ADMIN la abrió) → RESPONDIDA (se envió al
 * menos una respuesta por correo). Cualquiera puede pasar a ARCHIVADA y volver.
 */
@Service
@Transactional(readOnly = true)
public class NotificacionService {
    public static final String RECIBIDA = "RECIBIDA";
    public static final String LEIDA = "LEIDA";
    public static final String RESPONDIDA = "RESPONDIDA";
    public static final String ARCHIVADA = "ARCHIVADA";
    private static final List<String> ESTADOS_CONSULTA = List.of(RECIBIDA, LEIDA, RESPONDIDA, ARCHIVADA);

    private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final int MAX_GUARDADO = 2000; // columna notificacion.mensaje
    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("dd-MM-yyyy 'a las' HH:mm", Locale.forLanguageTag("es-CL"))
                    .withZone(ZoneId.of("America/Santiago"));

    private final NotificacionRepository repo;
    private final RespuestaConsultaRepository respuestas;
    private final ServicioCorreo correo;
    private final String avisoTienda;

    public NotificacionService(
            NotificacionRepository repo,
            RespuestaConsultaRepository respuestas,
            ServicioCorreo correo,
            @Value("${correo.aviso-tienda:}") String avisoTienda) {
        this.repo = repo;
        this.respuestas = respuestas;
        this.correo = correo;
        this.avisoTienda = avisoTienda == null ? "" : avisoTienda.trim();
    }

    // ------------------------------------------------------------------ formulario público

    /** Mismas reglas que valida el formulario de React. El correo es obligatorio para poder responder. */
    @Transactional
    public Notificacion registrarContacto(ContactoRequest r) {
        String nombre = texto(r.nombre());
        String mensaje = texto(r.mensaje());
        String correoCliente = texto(r.correo()).toLowerCase(Locale.ROOT);
        String telefono = texto(r.telefono());
        String asunto = texto(r.asunto());
        if (nombre.isEmpty()) throw new IllegalArgumentException("El nombre es obligatorio");
        if (nombre.length() > 100) throw new IllegalArgumentException("El nombre no puede superar los 100 caracteres");
        if (correoCliente.isEmpty()) throw new IllegalArgumentException("El correo es obligatorio para poder responderte");
        if (correoCliente.length() > 120 || !CORREO.matcher(correoCliente).matches()) {
            throw new IllegalArgumentException("Ingresa un correo válido");
        }
        if (telefono.length() > 20) throw new IllegalArgumentException("El teléfono no puede superar los 20 caracteres");
        if (asunto.length() > 150) throw new IllegalArgumentException("El asunto no puede superar los 150 caracteres");
        if (mensaje.isEmpty()) throw new IllegalArgumentException("El mensaje es obligatorio");
        if (mensaje.length() > 500) throw new IllegalArgumentException("El mensaje no puede superar los 500 caracteres");

        Notificacion n = new Notificacion();
        n.setTipo(TipoNotificacion.CONTACTO);
        n.setNombre(nombre);
        n.setCorreo(correoCliente);
        n.setTelefono(telefono.isEmpty() ? null : telefono);
        n.setAsunto(asunto.isEmpty() ? "Consulta desde el sitio web" : asunto);
        n.setMensaje(mensaje);
        n.setEstado(RECIBIDA);
        n.setFecha(Instant.now());
        n.setFechaActualizacion(n.getFecha());
        Notificacion guardada = repo.save(n);

        // Acuse de recibo al cliente y aviso opcional al buzón de la tienda (después de guardar)
        DespuesDeConfirmar.ejecutar(
                () -> {
                    correo.enviarEnSegundoPlano(
                            guardada.getCorreo(),
                            "Recibimos tu consulta #" + guardada.getId(),
                            "Hola " + guardada.getNombre() + ",\n\n"
                                    + "Gracias por escribirnos. Recibimos tu consulta y te responderemos a este correo a la brevedad "
                                    + "(normalmente dentro de 1 día hábil).\n\n"
                                    + "Asunto: " + guardada.getAsunto() + "\n\nFerretería Los Maestros",
                            guardada.getMensaje());
                    if (!avisoTienda.isEmpty()) {
                        correo.enviarEnSegundoPlano(
                                avisoTienda,
                                "Nueva consulta #" + guardada.getId() + ": " + guardada.getAsunto(),
                                "De: " + guardada.getNombre() + " <" + guardada.getCorreo() + ">"
                                        + (guardada.getTelefono() == null ? "" : "\nTeléfono: " + guardada.getTelefono())
                                        + "\n\nRespóndela desde el panel de administración → Mensajes.",
                                guardada.getMensaje());
                    }
                });
        return guardada;
    }

    // ------------------------------------------------------------------ bandeja del ADMIN

    /**
     * @param estado filtro opcional (RECIBIDA, LEIDA, RESPONDIDA, ARCHIVADA). Sin filtro se omiten las archivadas.
     * @param q búsqueda opcional en nombre, correo, asunto y mensaje (sin tildes ni mayúsculas)
     */
    public List<ConsultaDto> listarContactos(String estado, String q) {
        String filtro = texto(estado).toUpperCase(Locale.ROOT);
        if (!filtro.isEmpty() && !"TODAS".equals(filtro) && !ESTADOS_CONSULTA.contains(filtro)) {
            throw new IllegalArgumentException("Estado no válido: " + String.join(", ", ESTADOS_CONSULTA));
        }
        String buscar = normalizar(q);
        List<Notificacion> consultas =
                repo.findByTipoOrderByFechaDesc(TipoNotificacion.CONTACTO).stream()
                        .filter(n -> filtro.isEmpty() ? !ARCHIVADA.equals(n.getEstado()) : "TODAS".equals(filtro) || filtro.equals(n.getEstado()))
                        .filter(n -> buscar.isEmpty() || normalizar(n.getNombre() + " " + n.getCorreo() + " " + n.getAsunto() + " " + n.getMensaje()).contains(buscar))
                        .toList();
        Map<Long, List<RespuestaConsulta>> porConsulta =
                consultas.isEmpty()
                        ? Map.of()
                        : respuestas.findByIdConsultaIn(consultas.stream().map(Notificacion::getId).toList()).stream()
                                .collect(Collectors.groupingBy(RespuestaConsulta::getIdConsulta));
        return consultas.stream()
                .map(n -> {
                    List<RespuestaConsulta> rs = porConsulta.getOrDefault(n.getId(), List.of());
                    Instant ultima = rs.stream().map(RespuestaConsulta::getFecha).max(Comparator.naturalOrder()).orElse(null);
                    return ConsultaDto.de(n, rs.size(), ultima);
                })
                .toList();
    }

    public ConsultaDetalle detalle(Long id) {
        Notificacion n = consulta(id);
        List<RespuestaConsulta> rs = respuestas.findByIdConsultaOrderByFechaAscIdAsc(id);
        Instant ultima = rs.isEmpty() ? null : rs.get(rs.size() - 1).getFecha();
        return new ConsultaDetalle(ConsultaDto.de(n, rs.size(), ultima), rs);
    }

    public ResumenBandeja resumen() {
        Map<String, Long> conteo =
                repo.findByTipoOrderByFechaDesc(TipoNotificacion.CONTACTO).stream()
                        .collect(Collectors.groupingBy(Notificacion::getEstado, Collectors.counting()));
        long total = conteo.values().stream().mapToLong(Long::longValue).sum();
        return new ResumenBandeja(
                total,
                conteo.getOrDefault(RECIBIDA, 0L),
                conteo.getOrDefault(LEIDA, 0L),
                conteo.getOrDefault(RESPONDIDA, 0L),
                conteo.getOrDefault(ARCHIVADA, 0L),
                correo.esReal());
    }

    @Transactional
    public ConsultaDetalle marcarContacto(Long id, String estado) {
        Notificacion n = consulta(id);
        String nuevo = texto(estado).toUpperCase(Locale.ROOT);
        if (!ESTADOS_CONSULTA.contains(nuevo)) {
            throw new IllegalArgumentException("Estado no válido: " + String.join(", ", ESTADOS_CONSULTA));
        }
        n.setEstado(nuevo);
        n.setFechaActualizacion(Instant.now());
        repo.save(n);
        return detalle(id);
    }

    /**
     * Envía la respuesta del ADMIN por correo a quien escribió y la guarda en el hilo.
     * Si el servidor SMTP falla, la respuesta se guarda como FALLIDA y se responde 503 con el motivo,
     * para que el ADMIN lo sepa y reintente. La consulta queda RESPONDIDA solo si el envío no falló.
     */
    @Transactional(noRollbackFor = ServicioNoDisponibleException.class)
    public ConsultaDetalle responder(Long id, RespuestaRequest r, UsuarioActual admin) {
        Notificacion n = consulta(id);
        if (n.getCorreo() == null || n.getCorreo().isBlank()) {
            throw new IllegalStateException("Esta consulta no tiene correo de contacto"
                    + (n.getTelefono() == null ? "" : ". Llama al " + n.getTelefono()));
        }
        String mensaje = texto(r.mensaje());
        if (mensaje.isEmpty()) throw new IllegalArgumentException("Escribe la respuesta");
        if (mensaje.length() > 5000) throw new IllegalArgumentException("La respuesta admite hasta 5000 caracteres");
        String asunto = texto(r.asunto());
        if (asunto.isEmpty()) asunto = n.getAsunto().regionMatches(true, 0, "Re:", 0, 3) ? n.getAsunto() : "Re: " + n.getAsunto();
        if (asunto.length() > 150) throw new IllegalArgumentException("El asunto no puede superar los 150 caracteres");

        String citado =
                Boolean.FALSE.equals(r.citarOriginal())
                        ? null
                        : "El " + FECHA.format(n.getFecha()) + ", " + n.getNombre() + " <" + n.getCorreo() + "> escribió:\n" + n.getMensaje();
        ServicioCorreo.Resultado envio = correo.enviar(n.getCorreo(), asunto, mensaje, citado);

        RespuestaConsulta resp = new RespuestaConsulta();
        resp.setIdConsulta(n.getId());
        resp.setPara(n.getCorreo());
        resp.setAsunto(asunto);
        resp.setMensaje(mensaje);
        resp.setAutorCorreo(admin.correo());
        resp.setAutorNombre(texto(admin.nombre()).isEmpty() ? null : texto(admin.nombre()));
        resp.setEstadoEnvio(envio.estado());
        resp.setErrorEnvio(envio.error());
        resp.setFecha(Instant.now());
        respuestas.save(resp);
        registrarCorreo(n.getCorreo(), asunto, mensaje, envio);

        if (envio.fallo()) {
            throw new ServicioNoDisponibleException("No se pudo enviar el correo: " + envio.error() + ". Intenta nuevamente.", null);
        }
        n.setEstado(RESPONDIDA);
        n.setFechaActualizacion(Instant.now());
        repo.save(n);
        return detalle(id);
    }

    // ------------------------------------------------------------------ correos del sistema

    /** Lo usan ventas y pagos (rol SERVICIO) para avisar al cliente. */
    @Transactional
    public Notificacion enviarCorreo(CorreoRequest r) {
        String para = texto(r.para());
        String mensaje = texto(r.mensaje());
        if (para.isEmpty() || mensaje.isEmpty()) throw new IllegalArgumentException("Faltan los campos para y mensaje");
        if (!CORREO.matcher(para).matches()) throw new IllegalArgumentException("El destinatario no es un correo válido");
        String asunto = texto(r.asunto()).isEmpty() ? "Ferretería Los Maestros" : texto(r.asunto());
        if (asunto.length() > 150) asunto = asunto.substring(0, 150);
        ServicioCorreo.Resultado envio = correo.enviar(para, asunto, mensaje, null);
        return registrarCorreo(para, asunto, mensaje, envio);
    }

    public List<Notificacion> listar() {
        return repo.findAllByOrderByFechaDesc();
    }

    public AlertaStockResponse alertaStock(AlertaStockRequest request) {
        return new AlertaStockResponse("ALERTA_STOCK", request.producto(), "SIMULADA");
    }

    // ------------------------------------------------------------------ apoyo

    private Notificacion registrarCorreo(String para, String asunto, String mensaje, ServicioCorreo.Resultado envio) {
        Notificacion n = new Notificacion();
        n.setTipo(TipoNotificacion.CORREO);
        n.setPara(para);
        n.setAsunto(asunto);
        // El historial guarda hasta 2000 caracteres; el correo enviado va completo
        n.setMensaje(mensaje.length() > MAX_GUARDADO ? mensaje.substring(0, MAX_GUARDADO - 1) + "…" : mensaje);
        n.setEstado(envio.estado().name());
        n.setErrorEnvio(envio.error());
        n.setFecha(Instant.now());
        n.setFechaActualizacion(n.getFecha());
        return repo.save(n);
    }

    private Notificacion consulta(Long id) {
        return repo.findById(id)
                .filter(n -> n.getTipo() == TipoNotificacion.CONTACTO)
                .orElseThrow(() -> new NoSuchElementException("Consulta no encontrada"));
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }

    private static String normalizar(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
