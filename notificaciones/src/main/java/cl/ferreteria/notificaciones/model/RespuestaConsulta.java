package cl.ferreteria.notificaciones.model;

import jakarta.persistence.*;

import java.time.Instant;

/** Tabla respuesta_consulta (V2): respuesta enviada por correo a quien escribió una consulta. */
@Entity
@Table(name = "respuesta_consulta")
public class RespuestaConsulta {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "id_consulta")
    private Long idConsulta;

    private String para;
    private String asunto;

    @Column(length = 5000)
    private String mensaje;

    @Column(name = "autor_correo")
    private String autorCorreo;

    @Column(name = "autor_nombre")
    private String autorNombre;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_envio")
    private EstadoEnvio estadoEnvio;

    @Column(name = "error_envio")
    private String errorEnvio;

    private Instant fecha;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getIdConsulta() { return idConsulta; }
    public void setIdConsulta(Long idConsulta) { this.idConsulta = idConsulta; }
    public String getPara() { return para; }
    public void setPara(String para) { this.para = para; }
    public String getAsunto() { return asunto; }
    public void setAsunto(String asunto) { this.asunto = asunto; }
    public String getMensaje() { return mensaje; }
    public void setMensaje(String mensaje) { this.mensaje = mensaje; }
    public String getAutorCorreo() { return autorCorreo; }
    public void setAutorCorreo(String autorCorreo) { this.autorCorreo = autorCorreo; }
    public String getAutorNombre() { return autorNombre; }
    public void setAutorNombre(String autorNombre) { this.autorNombre = autorNombre; }
    public EstadoEnvio getEstadoEnvio() { return estadoEnvio; }
    public void setEstadoEnvio(EstadoEnvio estadoEnvio) { this.estadoEnvio = estadoEnvio; }
    public String getErrorEnvio() { return errorEnvio; }
    public void setErrorEnvio(String errorEnvio) { this.errorEnvio = errorEnvio; }
    public Instant getFecha() { return fecha; }
    public void setFecha(Instant fecha) { this.fecha = fecha; }
}
