package cl.ferreteria.shared.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pide al microservicio de notificaciones que envíe un correo (POST /notificaciones/correo, con el
 * token técnico SERVICIO). Es "mejor esfuerzo": si notificaciones está caído se registra en el log y
 * la operación principal (venta, pago) NO falla por eso.
 *
 * <p>Se ejecuta después de confirmar la transacción ({@link DespuesDeConfirmar}) y en segundo plano:
 * un servidor SMTP lento nunca demora ni hace fallar la respuesta al cliente (por ejemplo, la cadena
 * pagos → ventas → notificaciones).
 */
@Component
public class AvisoCorreo {
    private static final Logger log = LoggerFactory.getLogger(AvisoCorreo.class);

    private final RestClient notificaciones;
    private final ExecutorService hilos =
            Executors.newFixedThreadPool(
                    2,
                    r -> {
                        Thread t = new Thread(r, "aviso-correo");
                        t.setDaemon(true);
                        return t;
                    });

    public AvisoCorreo(ClienteInterno cliente, @Value("${servicios.notificaciones.url:http://localhost:3006}") String url) {
        this.notificaciones = cliente.para(url);
    }

    public void enviar(String para, String asunto, String mensaje) {
        if (para == null || para.isBlank() || para.startsWith("servicio:")) return;
        DespuesDeConfirmar.ejecutar(() -> hilos.execute(() -> {
                    try {
                        notificaciones
                                .post()
                                .uri("/notificaciones/correo")
                                .body(Map.of("para", para, "asunto", asunto, "mensaje", mensaje))
                                .retrieve()
                                .toBodilessEntity();
                    } catch (RuntimeException e) {
                        log.warn("No se pudo enviar el correo '{}' a {}: {}", asunto, para, e.getMessage());
                    }
                }));
    }
}
