package cl.ferreteria.pagos.dto;

/** Datos bancarios para pagar por transferencia (GET /pagos/datos-transferencia, público). */
public record DatosTransferencia(
        String banco, String tipoCuenta, String numeroCuenta, String titular, String rut, String correoComprobante, int horasReserva) {}
