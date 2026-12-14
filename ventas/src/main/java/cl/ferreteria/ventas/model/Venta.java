package cl.ferreteria.ventas.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Tablas venta y venta_item (V1) + datos de cliente y entrega (V2). */
@Entity
@Table(name = "venta")
public class Venta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String folio;

    @Column(name = "correo_cliente")
    private String correoCliente;

    @Column(name = "nombre_cliente")
    private String nombreCliente;

    @Column(name = "telefono_cliente")
    private String telefonoCliente;

    @Enumerated(EnumType.STRING)
    private EstadoVenta estado;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_entrega")
    private TipoEntrega tipoEntrega = TipoEntrega.RETIRO;

    @Column(name = "direccion_entrega")
    private String direccionEntrega;

    private String comuna;
    private String notas;

    private Instant fecha;

    @Column(name = "fecha_actualizacion")
    private Instant fechaActualizacion;

    /** Suma de los productos (IVA incluido). */
    private Integer subtotal;

    @Column(name = "costo_despacho")
    private Integer costoDespacho;

    private Integer neto;
    private Integer iva;
    /** subtotal + costoDespacho. Es lo que se cobra. */
    private Integer total;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "venta_item", joinColumns = @JoinColumn(name = "venta_id"))
    private List<ItemVenta> items = new ArrayList<>();

    /** Seguimiento del pedido. Se carga aparte (tabla venta_historial) solo en el detalle. */
    @Transient
    private List<HistorialVenta> historial;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getFolio() { return folio; }
    public void setFolio(String folio) { this.folio = folio; }
    public String getCorreoCliente() { return correoCliente; }
    public void setCorreoCliente(String correoCliente) { this.correoCliente = correoCliente; }
    public String getNombreCliente() { return nombreCliente; }
    public void setNombreCliente(String nombreCliente) { this.nombreCliente = nombreCliente; }
    public String getTelefonoCliente() { return telefonoCliente; }
    public void setTelefonoCliente(String telefonoCliente) { this.telefonoCliente = telefonoCliente; }
    public EstadoVenta getEstado() { return estado; }
    public void setEstado(EstadoVenta estado) { this.estado = estado; }
    public TipoEntrega getTipoEntrega() { return tipoEntrega; }
    public void setTipoEntrega(TipoEntrega tipoEntrega) { this.tipoEntrega = tipoEntrega; }
    public String getDireccionEntrega() { return direccionEntrega; }
    public void setDireccionEntrega(String direccionEntrega) { this.direccionEntrega = direccionEntrega; }
    public String getComuna() { return comuna; }
    public void setComuna(String comuna) { this.comuna = comuna; }
    public String getNotas() { return notas; }
    public void setNotas(String notas) { this.notas = notas; }
    public Instant getFecha() { return fecha; }
    public void setFecha(Instant fecha) { this.fecha = fecha; }
    public Instant getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(Instant fechaActualizacion) { this.fechaActualizacion = fechaActualizacion; }
    public Integer getSubtotal() { return subtotal; }
    public void setSubtotal(Integer subtotal) { this.subtotal = subtotal; }
    public Integer getCostoDespacho() { return costoDespacho; }
    public void setCostoDespacho(Integer costoDespacho) { this.costoDespacho = costoDespacho; }
    public Integer getNeto() { return neto; }
    public void setNeto(Integer neto) { this.neto = neto; }
    public Integer getIva() { return iva; }
    public void setIva(Integer iva) { this.iva = iva; }
    public Integer getTotal() { return total; }
    public void setTotal(Integer total) { this.total = total; }
    public List<ItemVenta> getItems() { return items; }
    public void setItems(List<ItemVenta> items) { this.items = items; }
    public List<HistorialVenta> getHistorial() { return historial; }
    public void setHistorial(List<HistorialVenta> historial) { this.historial = historial; }
}
