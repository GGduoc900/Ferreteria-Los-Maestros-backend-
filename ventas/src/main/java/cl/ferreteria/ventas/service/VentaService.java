package cl.ferreteria.ventas.service;

import cl.ferreteria.shared.seguridad.UsuarioActual;
import cl.ferreteria.shared.web.AvisoCorreo;
import cl.ferreteria.shared.web.ClienteInterno;
import cl.ferreteria.ventas.dto.CrearVentaRequest;
import cl.ferreteria.ventas.dto.ItemRequest;
import cl.ferreteria.ventas.dto.LineaStock;
import cl.ferreteria.ventas.dto.MovimientoStockRequest;
import cl.ferreteria.ventas.dto.OpcionesEntrega;
import cl.ferreteria.ventas.dto.ResumenVentas;
import cl.ferreteria.ventas.model.EstadoVenta;
import cl.ferreteria.ventas.model.HistorialVenta;
import cl.ferreteria.ventas.model.ItemVenta;
import cl.ferreteria.ventas.model.TipoEntrega;
import cl.ferreteria.ventas.model.Venta;
import cl.ferreteria.ventas.repository.HistorialVentaRepository;
import cl.ferreteria.ventas.repository.VentaRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.text.NumberFormat;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lógica de ventas (pedidos de la tienda).
 *
 * <ul>
 *   <li>Al crear: inventario valida y descuenta el stock de todos los productos en una sola
 *       operación y devuelve los precios vigentes (el cliente nunca envía precios). El pedido queda
 *       PENDIENTE_PAGO, con el stock reservado.
 *   <li>El costo de despacho lo calcula {@link ReglasEntrega}. total = subtotal + despacho.
 *   <li>Los precios incluyen IVA (19 %): neto = total / 1,19 y IVA = total − neto.
 *   <li>El dueño de la venta es el correo que viene en el JWT. Un CLIENTE solo ve y anula las suyas.
 *   <li>Solo el servicio de pagos marca una venta como PAGADA (al aprobar un pago). El ADMIN avanza
 *       el pedido (preparación, despacho/retiro, entrega) solo hacia adelante.
 *   <li>Al anular, el stock vuelve a inventario.
 *   <li>Cada cambio queda en el historial (seguimiento) y se avisa al cliente por correo.
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class VentaService {
    private static final double FACTOR_IVA = 1.19;
    private static final int MAX_LINEAS = 50;
    private static final int MAX_CANTIDAD = 999;

    /** Orden de avance del pedido según el tipo de entrega. */
    private static final List<EstadoVenta> FLUJO_RETIRO =
            List.of(EstadoVenta.PAGADA, EstadoVenta.EN_PREPARACION, EstadoVenta.LISTA_PARA_RETIRO, EstadoVenta.ENTREGADA);

    private static final List<EstadoVenta> FLUJO_DESPACHO =
            List.of(EstadoVenta.PAGADA, EstadoVenta.EN_PREPARACION, EstadoVenta.EN_CAMINO, EstadoVenta.ENTREGADA);

    /** Estados en que el pedido espera una acción de la tienda. */
    private static final Set<EstadoVenta> POR_ATENDER =
            EnumSet.of(EstadoVenta.PAGADA, EstadoVenta.EN_PREPARACION, EstadoVenta.LISTA_PARA_RETIRO, EstadoVenta.EN_CAMINO);

    private final VentaRepository repo;
    private final HistorialVentaRepository historial;
    private final ClienteInterno cliente;
    private final RestClient inventario;
    private final ReglasEntrega entrega;
    private final AvisoCorreo correo;

    public VentaService(
            VentaRepository repo,
            HistorialVentaRepository historial,
            ClienteInterno cliente,
            ReglasEntrega entrega,
            AvisoCorreo correo,
            @Value("${servicios.inventario.url}") String urlInventario) {
        this.repo = repo;
        this.historial = historial;
        this.cliente = cliente;
        this.entrega = entrega;
        this.correo = correo;
        this.inventario = cliente.para(urlInventario);
    }

    public OpcionesEntrega opcionesEntrega() {
        return entrega.opciones();
    }

    // ------------------------------------------------------------------ crear

    @Transactional
    public Venta crear(CrearVentaRequest request, UsuarioActual usuario) {
        List<ItemRequest> pedidos = agruparYValidar(request.items() != null ? request.items() : request.productos());

        // Datos del cliente (por defecto, los del token)
        var datos = request.cliente();
        String nombre = texto(datos == null ? null : datos.nombre());
        if (nombre.isEmpty()) nombre = texto(usuario.nombre()).isEmpty() ? usuario.correo() : texto(usuario.nombre());
        String telefono = texto(datos == null ? null : datos.telefono());
        if (nombre.length() > 100) throw new IllegalArgumentException("El nombre no puede superar los 100 caracteres");
        if (!telefono.isEmpty()) {
            String digitos = telefono.replaceAll("\\D", "");
            if (digitos.length() < 8 || digitos.length() > 12 || telefono.length() > 20) {
                throw new IllegalArgumentException("Ingresa un teléfono válido (ej: +56 9 1234 5678)");
            }
        }

        // Entrega
        var e = request.entrega();
        TipoEntrega tipo = tipoEntrega(e == null ? null : e.tipo());
        String direccion = null;
        String comuna = null;
        if (tipo == TipoEntrega.DESPACHO) {
            direccion = texto(e.direccion());
            if (direccion.length() < 5) throw new IllegalArgumentException("Ingresa la dirección de despacho (calle y número)");
            if (direccion.length() > 200) throw new IllegalArgumentException("La dirección no puede superar los 200 caracteres");
            if (telefono.isEmpty()) throw new IllegalArgumentException("Para despacho necesitamos un teléfono de contacto");
            comuna =
                    entrega.comunaValida(e.comuna())
                            .orElseThrow(
                                    () ->
                                            new IllegalArgumentException(
                                                    "Por ahora despachamos solo a: " + String.join(", ", entrega.comunas())));
        }
        String notas = texto(request.notas());
        if (notas.length() > 300) throw new IllegalArgumentException("Las notas no pueden superar los 300 caracteres");

        // 1) Inventario descuenta el stock (todo o nada) y entrega los precios vigentes
        List<LineaStock> lineas = moverStock("/stock/descontar", pedidos);

        // 2) Se arma la venta con esos precios
        Venta venta = new Venta();
        venta.setCorreoCliente(usuario.correo());
        venta.setNombreCliente(nombre);
        venta.setTelefonoCliente(telefono.isEmpty() ? null : telefono);
        venta.setTipoEntrega(tipo);
        venta.setDireccionEntrega(direccion);
        venta.setComuna(comuna);
        venta.setNotas(notas.isEmpty() ? null : notas);
        venta.setEstado(EstadoVenta.PENDIENTE_PAGO);
        venta.setFecha(Instant.now());
        venta.setFechaActualizacion(venta.getFecha());
        venta.setItems(
                new ArrayList<>(
                        lineas.stream()
                                .map(l -> new ItemVenta(l.codigo(), l.nombre(), l.cantidad(), l.precioUnitario()))
                                .toList()));
        int subtotal = venta.getItems().stream().mapToInt(ItemVenta::getSubtotal).sum();
        int despacho = entrega.costo(tipo, subtotal);
        int total = subtotal + despacho;
        int neto = (int) Math.round(total / FACTOR_IVA);
        venta.setSubtotal(subtotal);
        venta.setCostoDespacho(despacho);
        venta.setTotal(total);
        venta.setNeto(neto);
        venta.setIva(total - neto);

        try {
            venta = repo.save(venta);
            venta.setFolio(String.format("B-%06d", venta.getId()));
            venta = repo.save(venta);
            registrarHistorial(venta, EstadoVenta.PENDIENTE_PAGO, "Pedido creado", usuario.correo());
        } catch (RuntimeException ex) {
            // Compensación: si no se pudo guardar la venta, se devuelve el stock descontado
            moverStock("/stock/reponer", pedidos);
            throw ex;
        }

        correo.enviar(venta.getCorreoCliente(), "Recibimos tu pedido " + venta.getFolio(), textoPedidoCreado(venta));
        return conHistorial(venta);
    }

    // ------------------------------------------------------------------ consultar

    public List<Venta> listar(UsuarioActual usuario, String estado) {
        List<Venta> ventas =
                usuario.puedeVerTodo()
                        ? repo.findAllByOrderByFechaDesc()
                        : repo.findByCorreoClienteOrderByFechaDesc(usuario.correo());
        if (estado == null || estado.isBlank()) return ventas;
        EstadoVenta filtro = estadoVenta(estado);
        return ventas.stream().filter(v -> v.getEstado() == filtro).toList();
    }

    public Venta obtener(Long id, UsuarioActual usuario) {
        return conHistorial(buscar(id, usuario));
    }

    public ResumenVentas resumen() {
        List<Venta> todas = repo.findAll();
        Map<String, Long> porEstado = new LinkedHashMap<>();
        for (EstadoVenta e : EstadoVenta.values()) porEstado.put(e.name(), 0L);
        todas.stream()
                .collect(Collectors.groupingBy(v -> v.getEstado().name(), Collectors.counting()))
                .forEach(porEstado::put);
        long porAtender = todas.stream().filter(v -> POR_ATENDER.contains(v.getEstado())).count();
        return new ResumenVentas(todas.size(), porAtender, porEstado);
    }

    // ------------------------------------------------------------------ cambiar estado

    /** ADMIN avanza el pedido; el servicio de pagos lo marca PAGADA. */
    @Transactional
    public Venta cambiarEstado(Long id, String estado, String motivo, UsuarioActual usuario) {
        if (estado == null || estado.isBlank()) throw new IllegalArgumentException("Falta el campo estado");
        EstadoVenta nuevo = estadoVenta(estado);
        if (nuevo == EstadoVenta.ANULADA) return anular(id, motivo, usuario);

        Venta venta = buscar(id, usuario);
        EstadoVenta actual = venta.getEstado();
        if (actual == nuevo) throw new IllegalStateException("El pedido ya está " + actual);
        if (actual == EstadoVenta.ANULADA || actual == EstadoVenta.ENTREGADA) {
            throw new IllegalStateException("El pedido ya está " + actual + " y no puede cambiar");
        }

        if (actual == EstadoVenta.PENDIENTE_PAGO) {
            // Pasar a PAGADA solo lo hace pagos al aprobar un pago: así siempre hay un pago registrado.
            if (nuevo != EstadoVenta.PAGADA || !usuario.esServicio()) {
                throw new IllegalStateException(
                        "El pedido aún no está pagado. Confirma el pago desde la sección de pagos o anúlalo.");
            }
        } else {
            List<EstadoVenta> flujo = venta.getTipoEntrega() == TipoEntrega.DESPACHO ? FLUJO_DESPACHO : FLUJO_RETIRO;
            int desde = flujo.indexOf(actual);
            int hasta = flujo.indexOf(nuevo);
            if (hasta < 0) {
                throw new IllegalStateException(
                        "El estado " + nuevo + " no corresponde a un pedido con " + venta.getTipoEntrega());
            }
            if (hasta <= desde) throw new IllegalStateException("El pedido solo puede avanzar (está " + actual + ")");
        }

        venta.setEstado(nuevo);
        venta.setFechaActualizacion(Instant.now());
        venta = repo.save(venta);
        registrarHistorial(venta, nuevo, texto(motivo).isEmpty() ? null : texto(motivo), usuario.correo());
        correo.enviar(venta.getCorreoCliente(), asuntoEstado(venta), textoEstado(venta, motivo));
        return conHistorial(venta);
    }

    @Transactional
    public Venta anular(Long id, String motivo, UsuarioActual usuario) {
        Venta venta = buscar(id, usuario);
        if (venta.getEstado() == EstadoVenta.ANULADA) throw new IllegalStateException("La venta ya está anulada");
        if (venta.getEstado() == EstadoVenta.ENTREGADA) throw new IllegalStateException("No se puede anular una venta entregada");
        if (!usuario.puedeVerTodo() && venta.getEstado() != EstadoVenta.PENDIENTE_PAGO) {
            throw new AccessDeniedException("Solo puedes anular pedidos que aún no están pagados");
        }
        boolean estabaPagada = venta.getEstado() != EstadoVenta.PENDIENTE_PAGO;
        moverStock(
                "/stock/reponer",
                venta.getItems().stream().map(i -> new ItemRequest(i.getCodigo(), i.getCantidad())).toList());
        venta.setEstado(EstadoVenta.ANULADA);
        venta.setFechaActualizacion(Instant.now());
        venta = repo.save(venta);

        String detalle = texto(motivo);
        if (detalle.isEmpty()) detalle = usuario.puedeVerTodo() ? "Anulado por la tienda" : "Anulado por el cliente";
        if (estabaPagada) detalle += ". Corresponde devolver el pago al cliente.";
        registrarHistorial(venta, EstadoVenta.ANULADA, detalle, usuario.correo());
        correo.enviar(venta.getCorreoCliente(), "Tu pedido " + venta.getFolio() + " fue anulado", textoEstado(venta, detalle));
        return conHistorial(venta);
    }

    public Venta comprobante(Long id, UsuarioActual usuario) {
        return obtener(id, usuario);
    }

    // ------------------------------------------------------------------ apoyo

    private Venta buscar(Long id, UsuarioActual usuario) {
        Venta venta = repo.findById(id).orElseThrow(() -> new NoSuchElementException("Venta no encontrada"));
        if (!usuario.puedeVerTodo() && !venta.getCorreoCliente().equalsIgnoreCase(usuario.correo())) {
            // Se responde 404 y no 403 para no revelar que la venta existe
            throw new NoSuchElementException("Venta no encontrada");
        }
        return venta;
    }

    private Venta conHistorial(Venta v) {
        v.setHistorial(historial.findByVentaIdOrderByFechaAscIdAsc(v.getId()));
        return v;
    }

    private void registrarHistorial(Venta v, EstadoVenta estado, String motivo, String autor) {
        historial.save(new HistorialVenta(v.getId(), estado, motivo, autor));
    }

    /** Une líneas repetidas del mismo código y valida cantidades. */
    private static List<ItemRequest> agruparYValidar(List<ItemRequest> items) {
        if (items == null || items.isEmpty()) throw new IllegalArgumentException("La venta debe tener al menos un producto");
        if (items.size() > MAX_LINEAS) throw new IllegalArgumentException("Un pedido admite hasta " + MAX_LINEAS + " productos distintos");
        Map<String, Integer> porCodigo = new LinkedHashMap<>();
        for (ItemRequest i : items) {
            if (i == null || i.codigo() == null || i.codigo().isBlank()) throw new IllegalArgumentException("Cada producto necesita su código");
            if (i.cantidad() == null || i.cantidad() < 1) throw new IllegalArgumentException("La cantidad de " + i.codigo() + " debe ser al menos 1");
            porCodigo.merge(i.codigo().trim().toUpperCase(Locale.ROOT), i.cantidad(), Integer::sum);
        }
        porCodigo.forEach(
                (codigo, cantidad) -> {
                    if (cantidad > MAX_CANTIDAD) throw new IllegalArgumentException("Máximo " + MAX_CANTIDAD + " unidades de " + codigo);
                });
        return porCodigo.entrySet().stream().map(x -> new ItemRequest(x.getKey(), x.getValue())).toList();
    }

    private static TipoEntrega tipoEntrega(String tipo) {
        if (tipo == null || tipo.isBlank()) return TipoEntrega.RETIRO;
        try {
            return TipoEntrega.valueOf(tipo.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Tipo de entrega no válido: usa RETIRO o DESPACHO");
        }
    }

    private static EstadoVenta estadoVenta(String estado) {
        try {
            return EstadoVenta.valueOf(estado.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Estado de venta no válido: " + estado);
        }
    }

    private List<LineaStock> moverStock(String ruta, List<ItemRequest> items) {
        List<LineaStock> lineas =
                cliente.llamar(
                        "inventario",
                        () ->
                                inventario
                                        .post()
                                        .uri(ruta)
                                        .body(new MovimientoStockRequest(items))
                                        .retrieve()
                                        .body(new ParameterizedTypeReference<List<LineaStock>>() {}));
        return lineas == null ? List.of() : lineas;
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }

    // ------------------------------------------------------------------ textos de los correos

    private static final Function<Integer, String> CLP =
            n -> {
                NumberFormat f = NumberFormat.getIntegerInstance(Locale.forLanguageTag("es-CL"));
                return "$" + f.format(n == null ? 0 : n);
            };

    private static String detalle(Venta v) {
        StringBuilder sb = new StringBuilder();
        for (ItemVenta i : v.getItems()) {
            sb.append("• ").append(i.getCantidad()).append(" × ").append(i.getNombre())
                    .append(" (").append(i.getCodigo()).append(") — ").append(CLP.apply(i.getSubtotal())).append('\n');
        }
        sb.append('\n').append("Subtotal: ").append(CLP.apply(v.getSubtotal())).append('\n');
        if (v.getTipoEntrega() == TipoEntrega.DESPACHO) {
            sb.append("Despacho: ").append(v.getCostoDespacho() == 0 ? "gratis" : CLP.apply(v.getCostoDespacho())).append('\n');
        }
        sb.append("Total: ").append(CLP.apply(v.getTotal())).append(" (IVA incluido)\n\n");
        if (v.getTipoEntrega() == TipoEntrega.DESPACHO) {
            sb.append("Entrega: despacho a ").append(v.getDireccionEntrega()).append(", ").append(v.getComuna()).append('\n');
        } else {
            sb.append("Entrega: retiro en tienda\n");
        }
        return sb.toString();
    }

    private static String saludo(Venta v) {
        return "Hola " + (v.getNombreCliente() == null ? "" : v.getNombreCliente()) + ",\n\n";
    }

    private static String textoPedidoCreado(Venta v) {
        return saludo(v)
                + "Recibimos tu pedido " + v.getFolio() + ". Lo mantendremos reservado mientras se confirma el pago.\n\n"
                + detalle(v)
                + "\nPuedes revisar el estado de tu pedido en la sección «Mis pedidos» del sitio.\n\n"
                + "Gracias por comprar en Ferretería Los Maestros.";
    }

    private static String asuntoEstado(Venta v) {
        return switch (v.getEstado()) {
            case PAGADA -> "Pago confirmado: pedido " + v.getFolio();
            case EN_PREPARACION -> "Estamos preparando tu pedido " + v.getFolio();
            case LISTA_PARA_RETIRO -> "Tu pedido " + v.getFolio() + " está listo para retiro";
            case EN_CAMINO -> "Tu pedido " + v.getFolio() + " va en camino";
            case ENTREGADA -> "Pedido " + v.getFolio() + " entregado";
            case ANULADA -> "Tu pedido " + v.getFolio() + " fue anulado";
            default -> "Actualización de tu pedido " + v.getFolio();
        };
    }

    private static String textoEstado(Venta v, String motivo) {
        String cuerpo =
                switch (v.getEstado()) {
                    case PAGADA -> "Confirmamos el pago de tu pedido. Te avisaremos cuando comencemos a prepararlo.";
                    case EN_PREPARACION -> "Ya estamos preparando tus productos.";
                    case LISTA_PARA_RETIRO -> "Tu pedido está listo. Puedes retirarlo en nuestro local presentando el número de pedido.";
                    case EN_CAMINO -> "Tu pedido salió a despacho y llegará pronto a " + v.getDireccionEntrega() + ", " + v.getComuna() + ".";
                    case ENTREGADA -> "Tu pedido fue entregado. ¡Gracias por tu compra!";
                    case ANULADA -> "Tu pedido fue anulado.";
                    default -> "Tu pedido cambió de estado: " + v.getEstado() + ".";
                };
        String nota = texto(motivo).isEmpty() ? "" : "\nDetalle: " + texto(motivo) + "\n";
        return saludo(v) + cuerpo + "\n" + nota + "\nPedido " + v.getFolio() + "\n" + detalle(v)
                + "\nFerretería Los Maestros";
    }
}
