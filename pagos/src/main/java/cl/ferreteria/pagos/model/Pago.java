package cl.ferreteria.pagos.model;

import jakarta.persistence.*;

import java.time.Instant;

/** Tabla pago (V1 + detalle V2). Nunca guarda el número completo de la tarjeta ni el CVV. */
@Entity
@Table(name = "pago")
public class Pago {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_venta")
    private Long idVenta;

    @Column(name = "folio_venta")
    private String folioVenta;

    @Column(name = "correo_cliente")
    private String correoCliente;

    private String metodo;
    private Integer monto;
    private String referencia;

    @Column(name = "tarjeta_ultimos4")
    private String tarjetaUltimos4;

    @Column(name = "tarjeta_marca")
    private String tarjetaMarca;

    private Integer cuotas;

    @Column(name = "codigo_autorizacion")
    private String codigoAutorizacion;

    /** Razón del rechazo (o nota del ADMIN al confirmar). */
    private String motivo;

    @Enumerated(EnumType.STRING)
    private EstadoPago estado;

    private Instant fecha;

    @Column(name = "fecha_actualizacion")
    private Instant fechaActualizacion;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getIdVenta() { return idVenta; }
    public void setIdVenta(Long idVenta) { this.idVenta = idVenta; }
    public String getFolioVenta() { return folioVenta; }
    public void setFolioVenta(String folioVenta) { this.folioVenta = folioVenta; }
    public String getCorreoCliente() { return correoCliente; }
    public void setCorreoCliente(String correoCliente) { this.correoCliente = correoCliente; }
    public String getMetodo() { return metodo; }
    public void setMetodo(String metodo) { this.metodo = metodo; }
    public Integer getMonto() { return monto; }
    public void setMonto(Integer monto) { this.monto = monto; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public String getTarjetaUltimos4() { return tarjetaUltimos4; }
    public void setTarjetaUltimos4(String tarjetaUltimos4) { this.tarjetaUltimos4 = tarjetaUltimos4; }
    public String getTarjetaMarca() { return tarjetaMarca; }
    public void setTarjetaMarca(String tarjetaMarca) { this.tarjetaMarca = tarjetaMarca; }
    public Integer getCuotas() { return cuotas; }
    public void setCuotas(Integer cuotas) { this.cuotas = cuotas; }
    public String getCodigoAutorizacion() { return codigoAutorizacion; }
    public void setCodigoAutorizacion(String codigoAutorizacion) { this.codigoAutorizacion = codigoAutorizacion; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public EstadoPago getEstado() { return estado; }
    public void setEstado(EstadoPago estado) { this.estado = estado; }
    public Instant getFecha() { return fecha; }
    public void setFecha(Instant fecha) { this.fecha = fecha; }
    public Instant getFechaActualizacion() { return fechaActualizacion; }
    public void setFechaActualizacion(Instant fechaActualizacion) { this.fechaActualizacion = fechaActualizacion; }
}
