package cl.ferreteria.pagos.service;

import cl.ferreteria.pagos.dto.CambioEstadoVenta;
import cl.ferreteria.pagos.dto.DatosTransferencia;
import cl.ferreteria.pagos.dto.MetodoPagoDto;
import cl.ferreteria.pagos.dto.PagoRequest;
import cl.ferreteria.pagos.dto.ResultadoValidacion;
import cl.ferreteria.pagos.dto.VentaRemota;
import cl.ferreteria.pagos.model.EstadoPago;
import cl.ferreteria.pagos.model.Pago;
import cl.ferreteria.pagos.repository.PagoRepository;
import cl.ferreteria.shared.seguridad.UsuarioActual;
import cl.ferreteria.shared.web.AvisoCorreo;
import cl.ferreteria.shared.web.ClienteInterno;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.security.SecureRandom;
import java.text.NumberFormat;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * Pasarela de pago SIMULADA (no se conecta a un banco), integrada con ventas:
 *
 * <ol>
 *   <li>Consulta la venta a ventas: debe existir, ser del cliente y estar PENDIENTE_PAGO, y no tener
 *       otro pago aprobado o pendiente (evita cobrar dos veces).
 *   <li>El monto siempre es el total de la venta (si el cliente envía otro, se rechaza).
 *   <li>Tarjeta (crédito/débito): se aprueba al instante y la venta pasa a PAGADA. Las tarjetas
 *       terminadas en 0002 simulan un rechazo del banco (el pago queda RECHAZADO y se puede reintentar).
 *   <li>Transferencia y pago en tienda: quedan PENDIENTE hasta que un ADMIN los confirme.
 *   <li>Efectivo: solo lo registra un ADMIN en caja y se aprueba al instante.
 * </ol>
 */
@Service
@Transactional(readOnly = true)
public class PagoService {
    public static final String TARJETA_CREDITO = "TARJETA_CREDITO";
    public static final String TARJETA_DEBITO = "TARJETA_DEBITO";
    public static final String TRANSFERENCIA = "TRANSFERENCIA";
    public static final String EN_TIENDA = "EN_TIENDA";
    public static final String EFECTIVO = "EFECTIVO";

    /** Tarjetas terminadas en estos dígitos simulan un rechazo del banco. */
    public static final String SUFIJO_RECHAZO = "0002";

    private static final List<MetodoPagoDto> METODOS =
            List.of(
                    new MetodoPagoDto(TARJETA_CREDITO, "Tarjeta de crédito", "Visa, Mastercard o American Express. Hasta 12 cuotas.", true, true),
                    new MetodoPagoDto(TARJETA_DEBITO, "Tarjeta de débito", "Redcompra y débito Visa/Mastercard.", true, true),
                    new MetodoPagoDto(TRANSFERENCIA, "Transferencia bancaria", "Preparamos el pedido al confirmar la transferencia.", true, false),
                    new MetodoPagoDto(EN_TIENDA, "Pago en tienda", "Reserva tu pedido y paga al retirarlo.", true, false),
                    new MetodoPagoDto(EFECTIVO, "Efectivo en caja", "Registrado por el personal de la tienda.", false, true));

    private static final Set<EstadoPago> EN_CURSO = EnumSet.of(EstadoPago.APROBADO, EstadoPago.PENDIENTE);
    private static final SecureRandom AZAR = new SecureRandom();

    private final PagoRepository repo;
    private final ClienteInterno cliente;
    private final RestClient ventas;
    private final AvisoCorreo correo;
    private final DatosTransferencia transferencia;

    public PagoService(
            PagoRepository repo,
            ClienteInterno cliente,
            AvisoCorreo correo,
            @Value("${servicios.ventas.url}") String urlVentas,
            @Value("${pagos.transferencia.banco:Banco de Chile}") String banco,
            @Value("${pagos.transferencia.tipo-cuenta:Cuenta corriente}") String tipoCuenta,
            @Value("${pagos.transferencia.numero:000-00000-00}") String numero,
            @Value("${pagos.transferencia.titular:Ferretería Los Maestros SpA}") String titular,
            @Value("${pagos.transferencia.rut:76.000.000-0}") String rut,
            @Value("${pagos.transferencia.correo:pagos@losmaestros.cl}") String correoComprobante,
            @Value("${pagos.horas-reserva:48}") int horasReserva) {
        this.repo = repo;
        this.cliente = cliente;
        this.correo = correo;
        this.ventas = cliente.para(urlVentas);
        this.transferencia = new DatosTransferencia(banco, tipoCuenta, numero, titular, rut, correoComprobante, horasReserva);
    }

    public List<MetodoPagoDto> metodosPago() {
        return METODOS;
    }

    public DatosTransferencia datosTransferencia() {
        return transferencia;
    }

    public ResultadoValidacion validar(PagoRequest request, UsuarioActual usuario) {
        String metodo = metodoValido(request, usuario);
        VentaRemota venta = ventaPagable(request, usuario);
        return new ResultadoValidacion(true, estadoInicial(metodo, request).name(), venta.total());
    }

    // ------------------------------------------------------------------ pagar

    @Transactional
    public Pago crear(PagoRequest request, UsuarioActual usuario) {
        String metodo = metodoValido(request, usuario);
        validarTarjeta(metodo, request);
        String referencia = texto(request.referencia());
        if (referencia.length() > 60) throw new IllegalArgumentException("La referencia admite hasta 60 caracteres");
        VentaRemota venta = ventaPagable(request, usuario);

        Pago pago = new Pago();
        pago.setIdVenta(venta.id());
        pago.setFolioVenta(venta.folio());
        pago.setCorreoCliente(venta.correoCliente());
        pago.setMetodo(metodo);
        pago.setMonto(venta.total());
        pago.setReferencia(referencia.isEmpty() ? null : referencia);
        if (esTarjeta(metodo)) {
            PagoRequest.DatosTarjeta t = request.tarjeta();
            pago.setTarjetaUltimos4(t.ultimos4());
            pago.setTarjetaMarca(texto(t.marca()).isEmpty() ? null : texto(t.marca()));
            pago.setCuotas(TARJETA_CREDITO.equals(metodo) ? cuotas(t) : 1);
        }
        EstadoPago estado = estadoInicial(metodo, request);
        pago.setEstado(estado);
        if (estado == EstadoPago.APROBADO) pago.setCodigoAutorizacion(String.format("%06d", AZAR.nextInt(1_000_000)));
        if (estado == EstadoPago.RECHAZADO) {
            pago.setMotivo("El banco emisor rechazó la transacción. Revisa los datos o usa otro medio de pago.");
        }
        pago.setFecha(Instant.now());
        pago.setFechaActualizacion(pago.getFecha());
        pago = repo.save(pago);

        switch (estado) {
            // ventas cambia el pedido a PAGADA y le avisa al cliente por correo
            case APROBADO -> marcarVentaPagada(venta.id(), metodo);
            case PENDIENTE -> correo.enviar(venta.correoCliente(), asuntoPendiente(venta), textoPendiente(venta, metodo));
            default -> { /* RECHAZADO: el cliente lo ve en pantalla y puede reintentar */ }
        }
        return pago;
    }

    /** ADMIN confirma (o rechaza) una transferencia o un pago en tienda pendiente. */
    @Transactional
    public Pago cambiarEstado(Long id, String estado, String motivo) {
        Pago pago = repo.findById(id).orElseThrow(() -> new NoSuchElementException("Pago no encontrado"));
        if (pago.getEstado() != EstadoPago.PENDIENTE) throw new IllegalStateException("El pago ya fue " + pago.getEstado());
        EstadoPago nuevo;
        try {
            nuevo = EstadoPago.valueOf(estado == null ? "" : estado.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Estado no válido: usa APROBADO o RECHAZADO");
        }
        if (nuevo == EstadoPago.PENDIENTE) throw new IllegalArgumentException("Estado no válido: usa APROBADO o RECHAZADO");
        String nota = texto(motivo);
        if (nota.length() > 300) throw new IllegalArgumentException("El motivo admite hasta 300 caracteres");
        if (nuevo == EstadoPago.RECHAZADO && nota.isEmpty()) {
            throw new IllegalArgumentException("Indica el motivo del rechazo (se le informa al cliente)");
        }
        pago.setEstado(nuevo);
        pago.setMotivo(nota.isEmpty() ? null : nota);
        pago.setFechaActualizacion(Instant.now());
        if (nuevo == EstadoPago.APROBADO) pago.setCodigoAutorizacion(String.format("%06d", AZAR.nextInt(1_000_000)));
        pago = repo.save(pago);

        if (nuevo == EstadoPago.APROBADO) {
            marcarVentaPagada(pago.getIdVenta(), pago.getMetodo());
        } else {
            correo.enviar(
                    pago.getCorreoCliente(),
                    "No pudimos confirmar el pago del pedido " + pago.getFolioVenta(),
                    "Hola,\n\nNo pudimos confirmar el pago de tu pedido " + pago.getFolioVenta() + ".\nMotivo: " + nota
                            + "\n\nPuedes intentar pagar nuevamente desde «Mis pedidos» o responder este correo.\n\n"
                            + "Ferretería Los Maestros");
        }
        return pago;
    }

    // ------------------------------------------------------------------ consultar

    public List<Pago> listar(UsuarioActual usuario, Long idVenta) {
        if (idVenta != null) {
            return repo.findByIdVentaOrderByFechaDesc(idVenta).stream()
                    .filter(p -> usuario.puedeVerTodo() || p.getCorreoCliente().equalsIgnoreCase(usuario.correo()))
                    .toList();
        }
        return usuario.puedeVerTodo()
                ? repo.findAllByOrderByFechaDesc()
                : repo.findByCorreoClienteOrderByFechaDesc(usuario.correo());
    }

    public Pago obtener(Long id, UsuarioActual usuario) {
        Pago pago = repo.findById(id).orElseThrow(() -> new NoSuchElementException("Pago no encontrado"));
        if (!usuario.puedeVerTodo() && !pago.getCorreoCliente().equalsIgnoreCase(usuario.correo())) {
            throw new NoSuchElementException("Pago no encontrado");
        }
        return pago;
    }

    // ------------------------------------------------------------------ apoyo

    private String metodoValido(PagoRequest r, UsuarioActual usuario) {
        if (r.idVenta() == null) throw new IllegalArgumentException("Falta el campo idVenta");
        String metodo = texto(r.metodo()).toUpperCase(Locale.ROOT);
        MetodoPagoDto m =
                METODOS.stream()
                        .filter(x -> x.codigo().equals(metodo))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Método de pago no válido"));
        if (!m.enLinea() && !usuario.esAdmin()) {
            throw new AccessDeniedException("El método " + m.nombre() + " solo lo registra la tienda");
        }
        return metodo;
    }

    private static void validarTarjeta(String metodo, PagoRequest r) {
        if (!esTarjeta(metodo)) return;
        PagoRequest.DatosTarjeta t = r.tarjeta();
        if (t == null || t.ultimos4() == null || !t.ultimos4().matches("\\d{4}")) {
            throw new IllegalArgumentException("Faltan los datos de la tarjeta (últimos 4 dígitos)");
        }
        if (texto(t.marca()).length() > 30) throw new IllegalArgumentException("Marca de tarjeta no válida");
        if (TARJETA_CREDITO.equals(metodo)) cuotas(t);
    }

    private static int cuotas(PagoRequest.DatosTarjeta t) {
        int c = t.cuotas() == null ? 1 : t.cuotas();
        if (c < 1 || c > 12) throw new IllegalArgumentException("Las cuotas deben estar entre 1 y 12");
        return c;
    }

    private static boolean esTarjeta(String metodo) {
        return TARJETA_CREDITO.equals(metodo) || TARJETA_DEBITO.equals(metodo);
    }

    private static EstadoPago estadoInicial(String metodo, PagoRequest r) {
        if (esTarjeta(metodo)) {
            boolean rechazo = r.tarjeta() != null && SUFIJO_RECHAZO.equals(r.tarjeta().ultimos4());
            return rechazo ? EstadoPago.RECHAZADO : EstadoPago.APROBADO;
        }
        return EFECTIVO.equals(metodo) ? EstadoPago.APROBADO : EstadoPago.PENDIENTE;
    }

    private VentaRemota ventaPagable(PagoRequest r, UsuarioActual usuario) {
        VentaRemota venta =
                cliente.llamar("ventas", () -> ventas.get().uri("/ventas/{id}", r.idVenta()).retrieve().body(VentaRemota.class));
        if (venta == null) throw new NoSuchElementException("Venta no encontrada");
        if (!usuario.puedeVerTodo() && !venta.correoCliente().equalsIgnoreCase(usuario.correo())) {
            throw new NoSuchElementException("Venta no encontrada");
        }
        if (!"PENDIENTE_PAGO".equals(venta.estado())) {
            throw new IllegalStateException("El pedido " + venta.folio() + " no está pendiente de pago (" + venta.estado() + ")");
        }
        if (EN_TIENDA.equals(texto(r.metodo()).toUpperCase(Locale.ROOT)) && "DESPACHO".equals(venta.tipoEntrega())) {
            throw new IllegalArgumentException("El pago en tienda solo está disponible para pedidos con retiro en el local");
        }
        if (repo.existsByIdVentaAndEstadoIn(venta.id(), EN_CURSO)) {
            throw new IllegalStateException("El pedido " + venta.folio() + " ya tiene un pago registrado en espera de confirmación");
        }
        if (r.monto() != null && !r.monto().equals(venta.total())) {
            throw new IllegalArgumentException("El monto debe ser el total del pedido: " + venta.total());
        }
        return venta;
    }

    private void marcarVentaPagada(Long idVenta, String metodo) {
        String nombre = METODOS.stream().filter(m -> m.codigo().equals(metodo)).map(MetodoPagoDto::nombre).findFirst().orElse(metodo);
        cliente.llamar(
                "ventas",
                () ->
                        ventas.put()
                                .uri("/ventas/{id}/estado", idVenta)
                                .body(new CambioEstadoVenta("PAGADA", "Pago aprobado (" + nombre + ")"))
                                .retrieve()
                                .toBodilessEntity());
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }

    private static String clp(Integer n) {
        return "$" + NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CL")).format(n == null ? 0 : n);
    }

    private static String asuntoPendiente(VentaRemota v) {
        return "Pedido " + v.folio() + ": instrucciones de pago";
    }

    private String textoPendiente(VentaRemota v, String metodo) {
        String saludo = "Hola " + (v.nombreCliente() == null ? "" : v.nombreCliente()) + ",\n\n";
        if (TRANSFERENCIA.equals(metodo)) {
            DatosTransferencia d = transferencia;
            return saludo
                    + "Para completar tu pedido " + v.folio() + ", transfiere " + clp(v.total()) + " a:\n\n"
                    + "Banco: " + d.banco() + "\n"
                    + "Tipo de cuenta: " + d.tipoCuenta() + "\n"
                    + "N.º de cuenta: " + d.numeroCuenta() + "\n"
                    + "Titular: " + d.titular() + "\n"
                    + "RUT: " + d.rut() + "\n\n"
                    + "Indica el número de pedido " + v.folio() + " en el comentario y envía el comprobante a "
                    + d.correoComprobante() + ".\n"
                    + "Mantendremos tu pedido reservado por " + d.horasReserva() + " horas.\n\n"
                    + "Ferretería Los Maestros";
        }
        return saludo
                + "Reservamos tu pedido " + v.folio() + " por " + transferencia.horasReserva() + " horas.\n"
                + "Paga " + clp(v.total()) + " al retirarlo en el local (efectivo o tarjeta), indicando el número de pedido.\n\n"
                + "Ferretería Los Maestros";
    }
}
