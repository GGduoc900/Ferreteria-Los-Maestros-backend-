-- =====================================================================
-- Pagos · V2 · Detalle del pago
-- Solo se guardan los últimos 4 dígitos y la marca de la tarjeta:
-- nunca el número completo ni el código de seguridad.
-- =====================================================================
ALTER TABLE pago ADD COLUMN folio_venta VARCHAR(20);
ALTER TABLE pago ADD COLUMN tarjeta_ultimos4 VARCHAR(4);
ALTER TABLE pago ADD COLUMN tarjeta_marca VARCHAR(30);
ALTER TABLE pago ADD COLUMN cuotas INT;
ALTER TABLE pago ADD COLUMN codigo_autorizacion VARCHAR(12);
ALTER TABLE pago ADD COLUMN motivo VARCHAR(300);
ALTER TABLE pago ADD COLUMN fecha_actualizacion TIMESTAMP(6);

CREATE INDEX ix_pago_estado ON pago (estado);
