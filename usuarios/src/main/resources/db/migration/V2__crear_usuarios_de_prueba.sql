-- =====================================================================
-- Usuarios · V2 · Cuentas de prueba
--   admin@ferreteria.cl   / Admin123!    (ADMIN)
--   cliente@ferreteria.cl / Cliente123!  (CLIENTE)
-- Los hashes son BCrypt (costo 10). Cambiar o borrar estas cuentas en producción.
-- =====================================================================
INSERT INTO usuario (nombre, correo, telefono, contrasena, rol, activo) VALUES
  ('Administrador Los Maestros', 'admin@ferreteria.cl', '+56 51 255 0000',
   '$2a$10$.w8L/LJuAXoH5ftmvgZn9ekYsgxKbS8/tDpCME/O.aJ.gmOw.4qP.', 'ADMIN', TRUE),
  ('Cliente de Prueba', 'cliente@ferreteria.cl', '+56 9 1234 5678',
   '$2a$10$T81k42AS5nBLpKpYTuicrugvRjbSIggvvep1o4uBYjnHyp./HukNe', 'CLIENTE', TRUE);
