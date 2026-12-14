-- =====================================================================
-- Notificaciones · V2 · Bandeja de mensajes del ADMIN
--  - respuesta_consulta: cada respuesta que la tienda envía por correo
--    a quien escribió por el formulario de contacto (hilo de la consulta).
--  - notificacion: fecha de última actualización y error de envío.
-- Estados de una consulta (tipo CONTACTO): RECIBIDA → LEIDA → RESPONDIDA, o ARCHIVADA.
-- Estados de un correo (tipo CORREO): ENVIADA, SIMULADA (SMTP sin configurar) o FALLIDA.
-- =====================================================================
ALTER TABLE notificacion ADD COLUMN fecha_actualizacion TIMESTAMP(6);
ALTER TABLE notificacion ADD COLUMN error_envio VARCHAR(300);

CREATE INDEX ix_notificacion_estado ON notificacion (estado);

CREATE TABLE respuesta_consulta (
    id             BIGINT        NOT NULL AUTO_INCREMENT,
    id_consulta    BIGINT        NOT NULL,
    para           VARCHAR(120)  NOT NULL,
    asunto         VARCHAR(150)  NOT NULL,
    mensaje        VARCHAR(5000) NOT NULL,
    autor_correo   VARCHAR(120),
    autor_nombre   VARCHAR(100),
    estado_envio   VARCHAR(20)   NOT NULL,
    error_envio    VARCHAR(300),
    fecha          TIMESTAMP(6)  NOT NULL,
    CONSTRAINT pk_respuesta_consulta PRIMARY KEY (id),
    CONSTRAINT fk_respuesta_consulta FOREIGN KEY (id_consulta) REFERENCES notificacion (id) ON DELETE CASCADE
);

CREATE INDEX ix_respuesta_consulta ON respuesta_consulta (id_consulta);
