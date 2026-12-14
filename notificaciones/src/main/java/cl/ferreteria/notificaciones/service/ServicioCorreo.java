package cl.ferreteria.notificaciones.service;

import cl.ferreteria.notificaciones.model.EstadoEnvio;

import jakarta.mail.internet.MimeMessage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Envía correos por SMTP con {@link JavaMailSender} (texto plano + HTML con la marca de la tienda).
 *
 * <ul>
 *   <li>{@code correo.habilitado=false} (por defecto): no sale nada a internet; el correo se
 *       registra en el log y queda como SIMULADA. Así el proyecto funciona sin configurar SMTP.
 *   <li>{@code correo.habilitado=true} (perfil "correo"): se envía de verdad. Si el servidor SMTP
 *       falla, se devuelve FALLIDA con el motivo (la operación que lo pidió decide qué hacer).
 * </ul>
 */
@Component
public class ServicioCorreo {
    private static final Logger log = LoggerFactory.getLogger(ServicioCorreo.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final boolean habilitado;
    private final String remitente;
    private final String nombreRemitente;
    private final ExecutorService hilos =
            Executors.newSingleThreadExecutor(
                    r -> {
                        Thread t = new Thread(r, "correo-segundo-plano");
                        t.setDaemon(true);
                        return t;
                    });

    public ServicioCorreo(
            ObjectProvider<JavaMailSender> mailSender,
            @Value("${correo.habilitado:false}") boolean habilitado,
            @Value("${correo.remitente:contacto@losmaestros.cl}") String remitente,
            @Value("${correo.nombre-remitente:Ferretería Los Maestros}") String nombreRemitente) {
        this.mailSender = mailSender;
        this.habilitado = habilitado;
        this.remitente = remitente;
        this.nombreRemitente = nombreRemitente;
    }

    public record Resultado(EstadoEnvio estado, String error) {
        public boolean fallo() {
            return estado == EstadoEnvio.FALLIDA;
        }
    }

    /** true si los correos salen de verdad (SMTP configurado). */
    public boolean esReal() {
        return habilitado && mailSender.getIfAvailable() != null;
    }

    /**
     * @param texto cuerpo en texto plano (los saltos de línea se respetan en la versión HTML)
     * @param citado texto opcional que se muestra al final como mensaje original (respuestas)
     */
    public Resultado enviar(String para, String asunto, String texto, String citado) {
        if (!habilitado) {
            log.info("[CORREO SIMULADO] Para: {} | Asunto: {}\n{}", para, asunto, texto);
            return new Resultado(EstadoEnvio.SIMULADA, null);
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            log.warn("correo.habilitado=true pero no hay servidor SMTP configurado (spring.mail.host). Se simula.");
            return new Resultado(EstadoEnvio.SIMULADA, "SMTP no configurado");
        }
        try {
            MimeMessage mime = sender.createMimeMessage();
            MimeMessageHelper m = new MimeMessageHelper(mime, true, "UTF-8");
            m.setFrom(remitente, nombreRemitente);
            m.setReplyTo(remitente);
            m.setTo(para);
            m.setSubject(asunto);
            m.setText(textoPlano(texto, citado), html(asunto, texto, citado));
            sender.send(mime);
            log.info("Correo enviado a {} ({})", para, asunto);
            return new Resultado(EstadoEnvio.ENVIADA, null);
        } catch (Exception e) {
            String motivo = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            if (motivo.length() > 280) motivo = motivo.substring(0, 280);
            log.warn("No se pudo enviar el correo a {}: {}", para, motivo);
            return new Resultado(EstadoEnvio.FALLIDA, motivo);
        }
    }

    /** Igual que {@link #enviar}, sin esperar el resultado (acuses de recibo, avisos). */
    public void enviarEnSegundoPlano(String para, String asunto, String texto, String citado) {
        hilos.execute(() -> enviar(para, asunto, texto, citado));
    }

    // ------------------------------------------------------------------ plantilla

    private static String textoPlano(String texto, String citado) {
        if (citado == null || citado.isBlank()) return texto;
        return texto + "\n\n---------- Mensaje original ----------\n" + citado;
    }

    private String html(String asunto, String texto, String citado) {
        StringBuilder sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"UTF-8\"><title>")
                .append(escapar(asunto))
                .append("</title></head><body style=\"margin:0;background:#f3f4f6;font-family:Arial,Helvetica,sans-serif;color:#1f2937\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\"><tr><td align=\"center\" style=\"padding:24px 12px\">")
                .append("<table role=\"presentation\" width=\"600\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:600px;width:100%;background:#ffffff;border-radius:10px;overflow:hidden\">")
                .append("<tr><td style=\"background:#1f3a5f;color:#ffffff;padding:18px 24px;font-size:18px\">Ferretería <strong>Los Maestros</strong></td></tr>")
                .append("<tr><td style=\"padding:24px;font-size:15px;line-height:1.55\">")
                .append(parrafos(texto));
        if (citado != null && !citado.isBlank()) {
            sb.append("<div style=\"margin-top:24px;padding:12px 16px;border-left:3px solid #d1d5db;color:#6b7280;font-size:13px\">")
                    .append("<div style=\"font-weight:bold;margin-bottom:6px\">Mensaje original</div>")
                    .append(parrafos(citado))
                    .append("</div>");
        }
        sb.append("</td></tr>")
                .append("<tr><td style=\"padding:14px 24px;background:#f9fafb;color:#6b7280;font-size:12px\">")
                .append(escapar(nombreRemitente))
                .append(" · Puedes responder directamente a este correo.</td></tr>")
                .append("</table></td></tr></table></body></html>");
        return sb.toString();
    }

    private static String parrafos(String texto) {
        return escapar(texto == null ? "" : texto).replace("\r\n", "\n").replace("\n", "<br>");
    }

    static String escapar(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '&' -> sb.append("&amp;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
