-- =====================================================================
-- Ventas · V2 · Datos del cliente, entrega (retiro o despacho) e
-- historial de estados del pedido (seguimiento).
-- total = subtotal (productos) + costo_despacho. Todo con IVA incluido.
-- =====================================================================
ALTER TABLE venta ADD COLUMN nombre_cliente VARCHAR(100);
ALTER TABLE venta ADD COLUMN telefono_cliente VARCHAR(20);
ALTER TABLE venta ADD COLUMN tipo_entrega VARCHAR(20) NOT NULL DEFAULT 'RETIRO';
ALTER TABLE venta ADD COLUMN direccion_entrega VARCHAR(200);
ALTER TABLE venta ADD COLUMN comuna VARCHAR(60);
ALTER TABLE venta ADD COLUMN notas VARCHAR(300);
ALTER TABLE venta ADD COLUMN subtotal INT NOT NULL DEFAULT 0;
ALTER TABLE venta ADD COLUMN costo_despacho INT NOT NULL DEFAULT 0;
ALTER TABLE venta ADD COLUMN fecha_actualizacion TIMESTAMP(6);

-- Las ventas anteriores no tenían despacho: su subtotal es el total
UPDATE venta SET subtotal = total WHERE subtotal = 0;

CREATE INDEX ix_venta_estado ON venta (estado);

CREATE TABLE venta_historial (
    id        BIGINT       NOT NULL AUTO_INCREMENT,
    venta_id  BIGINT       NOT NULL,
    estado    VARCHAR(30)  NOT NULL,
    motivo    VARCHAR(300),
    autor     VARCHAR(120),
    fecha     TIMESTAMP(6) NOT NULL,
    CONSTRAINT pk_venta_historial PRIMARY KEY (id),
    CONSTRAINT fk_venta_historial_venta FOREIGN KEY (venta_id) REFERENCES venta (id) ON DELETE CASCADE
);

CREATE INDEX ix_venta_historial_venta ON venta_historial (venta_id);
