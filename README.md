# Microservicios de Ferretería Los Maestros — Spring Boot

7 microservicios Java 17+ / Spring Boot 4.0.9 / Maven. Cada carpeta genera un JAR independiente con su propia base de datos, su documentación Swagger y seguridad JWT por roles. El frontend React (`ferreteria-los-maestros`) los consume a través del proxy de Vite.

## Servicios

| Servicio | Puerto | Qué hace | Swagger |
|---|---:|---|---|
| inventario | 3001 | Productos, precios y stock (fuente de verdad). CRUD + operaciones atómicas de stock | http://localhost:3001/swagger-ui.html |
| catalogo | 3002 | Vitrina pública: lee los productos de **inventario** y les agrega la descripción comercial | http://localhost:3002/swagger-ui.html |
| ventas | 3003 | Pedidos: **inventario** reserva el stock y entrega precios; despacho/retiro, neto/IVA/total, seguimiento por estados | http://localhost:3003/swagger-ui.html |
| pagos | 3004 | Pasarela simulada: tarjeta (aprobada/rechazada), transferencia y pago en tienda; marca la venta `PAGADA` | http://localhost:3004/swagger-ui.html |
| usuarios | 3005 | Registro (BCrypt), inicio de sesión (emite el **JWT**), perfil, cuentas y roles | http://localhost:3005/swagger-ui.html |
| notificaciones | 3006 | Formulario de contacto, **bandeja de mensajes del ADMIN con respuesta por correo (SMTP)** y correos del sistema | http://localhost:3006/swagger-ui.html |
| proveedores | 3007 | Proveedores y órdenes de compra | http://localhost:3007/swagger-ui.html |

Todos responden `GET /estado` (público).

## Requisitos
Java 17 o superior (probado con 21) y Maven 3.9+. MySQL es opcional.

## Compilar y ejecutar
```bash
mvn clean package
java -jar usuarios/target/usuarios-1.0.0.jar        # 3005  (emite los tokens)
java -jar inventario/target/inventario-1.0.0.jar    # 3001
java -jar catalogo/target/catalogo-1.0.0.jar        # 3002  (necesita inventario)
java -jar notificaciones/target/notificaciones-1.0.0.jar  # 3006
java -jar ventas/target/ventas-1.0.0.jar            # 3003  (carrito → pedido; necesita inventario)
java -jar pagos/target/pagos-1.0.0.jar              # 3004  (pagar; necesita ventas)
# opcional: proveedores (3007)
```
Para comprar se necesitan **usuarios, inventario, catálogo, ventas y pagos**; para la bandeja de mensajes, **notificaciones**.
En IntelliJ / VS Code también se puede ejecutar la clase `*Application` de cada módulo.

Luego, en el proyecto React: `npm run dev` → http://localhost:5173

## Cuentas de prueba (las crea la migración V2 de usuarios)

| Rol | Correo | Contraseña |
|---|---|---|
| ADMIN | `admin@ferreteria.cl` | `Admin123!` |
| CLIENTE | `cliente@ferreteria.cl` | `Cliente123!` |

## Base de datos y migraciones (Flyway)

Cada servicio tiene su esquema versionado en `src/main/resources/db/migration`:

| Servicio | Migraciones |
|---|---|
| inventario | `V1__crear_tabla_producto.sql`, `V2__cargar_productos_iniciales.sql` (85 productos) |
| catalogo | `V1__crear_tabla_descripcion_producto.sql`, `V2__cargar_descripciones_iniciales.sql` |
| ventas | `V1__crear_tablas_venta.sql` (venta + venta_item), `V2__datos_cliente_entrega_historial.sql` (cliente, entrega, despacho y tabla venta_historial) |
| pagos | `V1__crear_tabla_pago.sql`, `V2__detalle_pago.sql` (últimos 4 dígitos, marca, cuotas, autorización, motivo) |
| usuarios | `V1__crear_tabla_usuario.sql`, `V2__crear_usuarios_de_prueba.sql` (contraseñas BCrypt) |
| notificaciones | `V1__crear_tabla_notificacion.sql`, `V2__respuestas_y_envio_de_correos.sql` (tabla respuesta_consulta) |
| proveedores | Sin migraciones aún: Hibernate crea las tablas (`ddl-auto=update`) |

- Al arrancar, Flyway aplica las migraciones pendientes y las registra en la tabla `flyway_schema_history`. Hibernate **no** modifica el esquema (`ddl-auto=none`).
- Para cambiar el esquema se agrega un archivo nuevo (`V3__...sql`); nunca se edita uno ya aplicado.
- Por defecto se usa **H2 en archivo** (`./data/db/<servicio>`), sin instalar nada. Para empezar de cero, borra la carpeta `data/`.
- Con **MySQL** (Laragon/XAMPP): `--spring.profiles.active=mysql`. Las bases `ferreteria_<servicio>` se crean solas; usuario/clave con `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` (por defecto root/root).

## Seguridad (JWT + roles)

1. `POST http://localhost:3005/autenticacion/inicio-sesion` con `{ "correo", "contrasena" }` → `{ token, expiraEn, usuario }`.
2. En cada petición protegida: `Authorization: Bearer <token>`.
3. Cada servicio valida el token **localmente** (firma HMAC-SHA256 con la clave compartida `JWT_SECRETO`, vencimiento y emisor) y lee el claim `rol`.

| Rol | Puede |
|---|---|
| (sin sesión) | Ver el catálogo, enviar el formulario de contacto, registrarse, ver métodos de pago y opciones de entrega |
| CLIENTE | Lo anterior + crear pedidos, pagar, anular pedidos **no pagados** y ver **solo sus** pedidos/pagos, ver su perfil |
| ADMIN | Todo: CRUD de inventario, todos los pedidos y pagos (confirmar transferencias, avanzar y anular pedidos, registrar efectivo), usuarios y roles, proveedores, **bandeja de mensajes y respuestas por correo** |
| SERVICIO | Token técnico que usan los microservicios entre sí (catálogo→inventario, ventas→inventario, pagos→ventas) |

Respuestas: `401` sin token o token inválido/vencido · `403` sin el rol necesario · errores de negocio en JSON `{ "error", "estado", "fecha" }` (400 datos inválidos, 404 no existe, 409 conflicto, 503 otro servicio caído).

**Swagger con token:** abre el Swagger de usuarios, ejecuta *inicio-sesion*, copia el `token`, y en el Swagger de otro servicio pulsa **Authorize** y pégalo.

Variables de entorno: `JWT_SECRETO` (mín. 32 caracteres, **la misma en los 7 servicios**), `JWT_DURACION_MINUTOS` (120), `CORS_ORIGENES`, `PORT_<SERVICIO>`, `URL_INVENTARIO`, `URL_VENTAS`.

## Compra: carrito → pedido → pago → entrega

1. **Pedido** `POST /ventas` (CLIENTE) con `items` (solo códigos y cantidades), `cliente`, `entrega` y `notas`. Inventario descuenta el stock **todo o nada** y pone los precios: el cliente nunca envía precios. El pedido queda `PENDIENTE_PAGO` con el stock reservado.
2. **Despacho** lo calcula ventas (`ventas.despacho.*`): retiro gratis; despacho $4.990, gratis desde $60.000, solo a La Serena y Coquimbo. `GET /ventas/opciones-entrega` (público) entrega estas reglas al frontend.
3. **Pago** `POST /pagos` con `{ idVenta, metodo, monto?, tarjeta?: { ultimos4, marca, cuotas } }`. Responde 201 con `estado`:
   - `TARJETA_CREDITO` / `TARJETA_DEBITO` → `APROBADO` (código de autorización) y la venta pasa a `PAGADA`. Una tarjeta **terminada en 0002** simula un rechazo: `RECHAZADO` con `motivo`; el pedido sigue reservado y se puede reintentar.
   - `TRANSFERENCIA` y `EN_TIENDA` (solo con retiro) → `PENDIENTE` hasta que el ADMIN haga `PUT /pagos/{id}/estado` (`APROBADO` o `RECHAZADO` con motivo).
   - `EFECTIVO` → solo ADMIN (venta en caja).
   - Reglas: el monto debe ser el total, no se puede pagar dos veces (409) y nunca se guarda el número completo ni el CVV (solo los últimos 4 dígitos).
4. **Seguimiento**: el ADMIN avanza el pedido solo hacia adelante con `PUT /ventas/{id}/estado`: `PAGADA → EN_PREPARACION → LISTA_PARA_RETIRO` (retiro) o `EN_CAMINO` (despacho) `→ ENTREGADA`. `PAGADA` la pone solo el servicio de pagos. Anular (`ANULADA`) devuelve el stock. Cada cambio queda en `venta_historial` (se ve en `GET /ventas/{id}`).
5. **Correos al cliente**: pedido recibido, instrucciones de transferencia/pago en tienda, pago confirmado o rechazado y cada cambio de estado. Ventas y pagos los piden a notificaciones (`POST /notificaciones/correo` con token SERVICIO) **después de confirmar la transacción y en segundo plano**: si notificaciones está caído, la compra no falla.

## Bandeja de mensajes y respuesta por correo (ADMIN)

| Endpoint (notificaciones, 3006) | Qué hace |
|---|---|
| `POST /contacto` (público) | Guarda la consulta (nombre, **correo obligatorio**, teléfono, asunto, mensaje) y envía un acuse de recibo al cliente |
| `GET /contacto?estado=&q=` | Bandeja: `RECIBIDA` (sin leer), `LEIDA`, `RESPONDIDA`, `ARCHIVADA` o `TODAS`; sin filtro, todo menos archivadas |
| `GET /contacto/resumen` | Contadores (sin leer, respondidas…) y si el correo es real o simulado |
| `GET /contacto/{id}` | Consulta + hilo de respuestas |
| `PUT /contacto/{id}` | Cambiar estado (leído, archivar, no leído) |
| `POST /contacto/{id}/respuestas` | `{ mensaje, asunto?, citarOriginal? }` → envía el correo a quien escribió, lo guarda en el hilo y deja la consulta `RESPONDIDA`. Si el SMTP falla responde **503** con el motivo (queda registrado como `FALLIDA`) |

### Activar el envío real de correos (SMTP)

Por defecto los correos se **simulan**: se guardan en la base de datos y se escriben en el log de notificaciones (`[CORREO SIMULADO]`), así el proyecto funciona sin configurar nada. Para que salgan de verdad, inicia notificaciones con el perfil `correo`:

```bash
# Gmail: activa la verificación en 2 pasos y crea una "contraseña de aplicación"
export MAIL_USUARIO=tucuenta@gmail.com
export MAIL_CLAVE="xxxx xxxx xxxx xxxx"
export CORREO_REMITENTE=tucuenta@gmail.com          # el remitente debe ser la misma cuenta
export CORREO_AVISO_TIENDA=tucuenta@gmail.com       # opcional: aviso de cada consulta nueva
java -jar notificaciones/target/notificaciones-1.0.0.jar --spring.profiles.active=correo
# con MySQL: --spring.profiles.active=mysql,correo
```
En Windows (PowerShell) usa `$env:MAIL_USUARIO="..."`. Para probar sin escribir a personas reales sirve [Mailtrap](https://mailtrap.io) (`MAIL_HOST=sandbox.smtp.mailtrap.io`, `MAIL_PUERTO=2525`). Los correos llevan versión HTML con la marca de la tienda y `Reply-To` al correo de la tienda, así la respuesta del cliente llega a ese buzón.

## Estructura (igual en todos los servicios)

```
<servicio>/src/main/java/cl/ferreteria/<servicio>/
├── controller/   Rutas HTTP (+ anotaciones Swagger). Reciben DTOs y delegan en el service
├── service/      Lógica de negocio y validaciones (@Transactional)
├── repository/   Spring Data JPA
├── model/        Entidades JPA (mapeadas a las tablas de Flyway)
├── dto/          Requests y responses (records)
└── config/       SecurityConfig: reglas de acceso por rol
<servicio>/src/main/resources/db/migration/   Migraciones Flyway
```

El módulo `compartido` contiene: `JwtConfig` (validación/emisión JWT, CORS), `SeguridadBase` (reglas comunes), `GeneradorTokens`, `ClienteInterno` (RestClient con timeout y token de servicio), `OpenApiConfig` (Swagger + bearerAuth) y `ApiErrorHandler`.

## Probar a mano
`solicitudes.http` (extensión REST Client de VS Code o el cliente HTTP de IntelliJ) recorre el flujo completo: login → CRUD de inventario → venta → pago.

## Pendiente / mejoras
- Pasarela real (Webpay Plus / Mercado Pago) en vez de la simulada: el formulario de tarjeta lo pondría la pasarela.
- Liberar automáticamente el stock de pedidos `PENDIENTE_PAGO` vencidos (hoy los anula el ADMIN o el cliente).
- Recepción de órdenes de compra → sumar stock en inventario (`/stock/reponer` ya existe).
- Lista de revocación de tokens (hoy el cierre de sesión es del lado del cliente; el token vence solo).
- Gateway único (Spring Cloud Gateway) en vez del proxy de Vite.
