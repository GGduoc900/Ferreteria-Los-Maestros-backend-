package cl.ferreteria.ventas.model;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.*;

import java.time.Instant;

/** Tabla venta_historial (V2): cada cambio de estado del pedido, para el seguimiento. */
@Entity
@Table(name = "venta_historial")
public class HistorialVenta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @Column(name = "venta_id")
    private Long ventaId;

    @Enumerated(EnumType.STRING)
    private EstadoVenta estado;

    private String motivo;
    private String autor;
    private Instant fecha;

    public HistorialVenta() {}

    public HistorialVenta(Long ventaId, EstadoVenta estado, String motivo, String autor) {
        this.ventaId = ventaId;
        this.estado = estado;
        this.motivo = motivo;
        this.autor = autor;
        this.fecha = Instant.now();
    }

    public Long getId() { return id; }
    public Long getVentaId() { return ventaId; }
    public EstadoVenta getEstado() { return estado; }
    public String getMotivo() { return motivo; }
    public String getAutor() { return autor; }
    public Instant getFecha() { return fecha; }
}
