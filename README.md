# chit-go-back

Backend de Chit&Go. Java 21, Spring Boot 4.0.8 (Spring Framework 7), JPA con Flyway, MySQL 8.4 y WebSocket
(STOMP). Arquitectura hexagonal sobre un monolito modular.

Este README es para programar el back. El compose completo (base, back y front), con el que se levanta
Chit&Go para presentarlo, está en el repo de entrega.

## Cómo correrlo

1. Levantar MySQL con Docker: `docker compose up -d` (MySQL 8.4 en el puerto 3307, para no chocar con un MySQL instalado).
   Esperar a que `docker compose ps` lo muestre `healthy`. Si no hay `.env`, usa los valores
   por defecto de `.env.example`. Variables del back: `DB_URL`, `DB_USER`, `DB_PASSWORD`
   (por defecto `jdbc:mysql://localhost:3307/chitgo`, usuario y clave `chitgo`) y `JWT_CLAVE`, la
   clave para firmar la sesión (sin valor por defecto; si falta, el back usa una al azar y lo avisa
   en el log, ver `.env.example`). `IMAGENES_CARPETA` es la carpeta de las fotos de los platos (por
   defecto `./imagenes`, la raíz del repo si se corre desde IntelliJ; está en el `.gitignore`). Las
   `PUSH_*` son las del Web Push del mozo, también en `.env.example`: sin `PUSH_HABILITADO=true` queda apagado.
   Para bajarlo: `docker compose down` (con `-v` borra también los datos).
2. `mvn spring-boot:run -Dspring-boot.run.profiles=dev` (en PowerShell, el `-D...` entre comillas).
3. Probar: `GET http://localhost:8080/api/v1/ping`
4. Swagger: `http://localhost:8080/api/swagger-ui.html` (ver "La API (Swagger)").

## La API (Swagger)

Las rutas, los parámetros y las respuestas de cada endpoint están en Swagger, que arma springdoc a partir de
los controllers. Lo que no se ve ahí (la sesión, el WebSocket, las reglas que no dependen de un solo endpoint)
está en "Lo que Swagger no muestra".

| Cómo está levantado | Swagger | El JSON |
|---|---|---|
| El back solo, en IntelliJ | `http://localhost:8080/api/swagger-ui.html` | `http://localhost:8080/api/docs` |
| Con el front de Vite (`npm run dev`) | `http://localhost:5173/api/swagger-ui.html` | `http://localhost:5173/api/docs` |
| El compose del repo de entrega | `http://localhost/api/swagger-ui.html` | `http://localhost/api/docs` |

- Se prende solo con los perfiles `dev` y `demo`. En `application.yml` está apagado: sin perfil, esas rutas
  dan 404. Un perfil nuevo para presentar lo tiene que prender en su yml.
- Las rutas van adentro de `/api` para entrar por el mismo proxy que el front (el de Vite y el nginx de la
  entrega), con su cookie y su CSRF. La página redirige a `/api/swagger-ui/index.html`, y el YAML está en
  `/api/docs.yaml`.
- Son 13 grupos, por rol y pantalla ("Admin: carta", "Caja", "Gerente/Dueño", "Ping"…). El SuperAdmin no
  aparece (ver "SuperAdmin experimental"). `TagsDeSwaggerTest` falla si un controller nuevo no tiene su `@Tag`.

Para usar el "Try it out":

1. `GET /api/v1/ping`, en el grupo "Ping". La respuesta deja la cookie `XSRF-TOKEN`.
2. Un login: `POST /api/v1/auth/admin/login` con `{"email": "admin@laesquina.test", "password": "Chitgo2026!"}`,
   o el de PIN o el del mozo. La cookie de sesión queda en el navegador y viaja sola.
3. Con eso, el resto. Los permisos son los del rol que entró: un endpoint de otro rol da 403.

Swagger manda el header `X-XSRF-TOKEN` solo (`springdoc.swagger-ui.csrf.enabled`). La sesión no está declarada
como esquema de seguridad: la cookie es HttpOnly y el botón "Authorize" no la puede cargar. El WebSocket
(`/ws`) no está en Swagger: ver "El WebSocket".

## Estructura

### Los módulos

```
src/main/java/com/chitgo/
├── ChitGoApplication.java
├── compartido/   Lo que usan todos: las excepciones del dominio, Reloj, ReglasDelNegocio, el paginado, y la
│                 configuración de seguridad, WebSocket, errores, Swagger y el freno de la semilla demo.
│                 No tiene tablas.
├── usuarios/     usuario, rol, permiso, rol_permiso, local, empleado, turno, ausencia, mozo_mesa y
│                 suscripcion_push. HU-04 (entrar y salir), HU-14 (empleados y turnos), HU-16 (los Admin y
│                 las pantallas del Gerente/Dueño), la configuración del local (ST-43), el push del mozo y el
│                 script del alta.
├── menu/         categoria_menu, plato, etiqueta y plato_etiqueta. HU-12 (la carta del Admin, con las fotos)
│                 y HU-09 (disponibilidad).
├── pedidos/      mesa, cuenta, cliente_sesion, pedido, item_pedido, aviso y ticket. HU-01, 02 y 03 (el
│                 cliente), 05 (mozo), 07, 08 y 10 (Caja), 11 (Cocina), 13 (mesas y QR), 17 (pantalla), y
│                 las alertas de demora y de mesa sin mozo.
├── reportes/     No tiene tablas: lee pedido, item_pedido y plato con JDBC. Los reportes de HU-15.
└── auditoria/    registro_auditoria. El puerto Auditor que usan todos, la consulta de HU-15 y la retención
                  de 6 meses (RetencionDeAuditoria, todos los días a las 3).
```

### Las capas de un módulo

```
<módulo>/
├── dominio/            entidades y reglas (Pedido.aprobar, Pedido.cancelar), excepciones
│   └── puertos/        interfaces que piden los Services: repositorios, PublicadorDeEventos, Auditor
├── aplicacion/         un Service por caso de uso, con la transacción; arma los DTO
│   └── dto/
└── infraestructura/
    ├── web/            controllers y requests: validan, piden el permiso y llaman al Service
    ├── persistencia/   JpaRepository, adapters que implementan los puertos, consultas JDBC de lectura
    ├── websocket/      adapters que publican por STOMP
    └── ...             programacion (tareas agendadas), archivos (fotos), push, seguridad, script, arranque
```

No todos los módulos tienen todas: `reportes` no tiene entidades ni `dto`, y `compartido` tiene solo
`aplicacion`, `dominio` e `infraestructura`.

- **El dominio no depende de Spring ni de WebSocket.** Las reglas, como las transiciones del pedido, se
  prueban sin levantar nada. Las entidades sí llevan las anotaciones de JPA (`@Entity`, `@Version`): fue el
  atajo que se tomó el 14/10 para no tener una clase aparte por tabla. Los `JpaRepository` quedan en
  `persistencia`.
- **Los puertos son interfaces del dominio.** Las implementa un adapter de `infraestructura`
  (`PedidoRepositoryAdapter`, `PublicadorStomp`, `AuditorAdapter`), y el Service conoce solo la interfaz.
- **Los Services llevan la transacción**: `@Transactional`, o `TransactionTemplate` cuando hacen falta dos,
  como en `ResolverPedidoService`. Auditan y publican adentro de ella, y los eventos salen después del commit.
- **Los controllers no tienen lógica**: validan el request, piden el permiso con `@PreAuthorize` y llaman a
  un Service. Los errores los arma `ManejadorDeErrores` en ProblemDetail, salvo los del login
  (`ErroresDeIngreso`) y la confirmación del cierre de cuenta (`ErroresDeCierre`), que tienen los suyos.

### Cómo se hablan los módulos

- Por los puertos y las clases del dominio del otro módulo, no por sus adapters. `pedidos` lee la carta con
  `CartaRepository` de `menu` y pregunta los turnos con `MozoDeTurno` de `usuarios`. Al revés, `menu`
  define `PedidosConPlato` y `AvisoDeDisponibilidad`, y los implementa `pedidos`. Todos auditan con `Auditor`
  y reciben la sesión como `UsuarioAutenticado`, de `usuarios/dominio`.
- Una lectura que cruza tablas de dos módulos va en una sola consulta con `JOIN`, en
  `infraestructura/persistencia`, y devuelve un DTO (decidido el 20/10). Son `ReportesJdbcAdapter` (pedidos y
  platos), `ConsultaDeAuditoriaJdbc` (auditoría y usuarios) y dos consultas de `PedidoJpaRepository` (pedidos
  y platos). Si algún día se separan las bases, son las que hay que rehacer.
- Tres dependencias se saltean la regla, como están hoy:
  - `compartido` → `usuarios`: `SecurityConfig` y el WebSocket usan `FiltroDeSesion`, `AutenticadorPorToken`
    y `CookieDeSesion`, que son de `usuarios/infraestructura/seguridad`.
  - `usuarios` → `pedidos`: `NotificacionesPush` recibe `AvisoParaPush`, que es de
    `pedidos/infraestructura/websocket`.
  - `usuarios` → `reportes` y `auditoria`: los controllers del Gerente/Dueño (`ReportesGerenteController`,
    `AuditoriaGerenteController`) llaman a los Services de esos módulos.

### Un pedido de punta a punta

Caja aprueba un pedido: `POST /api/v1/caja/pedidos/{id}/aprobar`.

1. `pedidos/infraestructura/web/CajaController.aprobar`: lleva
   `@PreAuthorize("hasAuthority('pedido.aprobar_rechazar')")` y llama al Service, nada más.
2. `pedidos/aplicacion/ResolverPedidoService.aprobar` abre la transacción con un `TransactionTemplate`.
3. Busca el pedido con el puerto `PedidoRepository.buscarPorId`, con el local de la sesión: uno de otro local
   da 404.
4. `pedidos/dominio/Pedido.aprobar` es la regla: solo un pedido pendiente se aprueba. Si no, 409.
5. `PedidoRepository.guardar` lo guarda. Lo implementa `PedidoRepositoryAdapter`, con `PedidoJpaRepository`.
   Si otra caja lo resolvió un instante antes, choca con el `@Version`, la transacción se deshace y el
   Service abre otra de lectura para elegir el mensaje del 409.
6. `Auditor.registrar` deja el `APROBAR_PEDIDO`. Es el puerto del módulo `auditoria`, que implementa
   `AuditorAdapter`, en la misma transacción.
7. El puerto `PublicadorDeEventos`, que implementa `PublicadorStomp`, manda después del commit
   `PEDIDO_APROBADO` a Cocina, `APROBADO` al celular del cliente y `PEDIDO_RESUELTO` a todas las cajas.

Lo prueba `AprobacionDePedidosTest`, contra el MySQL del Compose.

### `src/main/resources`

| Archivo | Qué tiene |
|---|---|
| `application.yml` | La base, el puerto 8080, las reglas del negocio, las variables de entorno y Swagger apagado. Va con todos los perfiles |
| `application-dev.yml` | Suma la semilla de `db/dev`, las cookies sin `Secure` y Swagger prendido |
| `application-demo.yml` | Suma la semilla de `db/demo` y Swagger prendido. Es el del repo de entrega |
| `application-script.yml` | Para los comandos del alta de un local: solo `db/migration`, sin tareas agendadas ni push (ver "Alta de un local") |
| `db/migration/` | El esquema, de `V1__esquema_inicial.sql` a `V12__ver_accesos_del_local.sql`. Corre con todos los perfiles |
| `db/dev/R__datos_de_prueba.sql` | Los datos de prueba (ver "Datos de prueba (dev)") |
| `db/demo/V100__datos_de_la_demo.sql` | La semilla de la entrega (ver "Datos de la demo") |

La conexión a MySQL va en UTC (`connectionTimeZone` en `application.yml`), igual que los `Instant` de Java.
Al mirar la base a mano, las columnas `TIMESTAMP` se ven en la zona de tu sesión de MySQL.

### `src/test`

- Los paquetes copian los de `main`: el test de una clase está en el mismo paquete. Suma `pruebas/`, con lo
  que comparten los tests (`CsrfReal`, `Entidades`, `ImagenesDePrueba`), y `carga/`.
- **Los que levantan Spring (`@SpringBootTest`) necesitan el MySQL del Compose** y la semilla de dev; la
  mayoría lleva `@ActiveProfiles("dev")`. Los del dominio y los de los Services con puertos de mentira no
  necesitan nada.
- `src/test/resources/config/application.yml` pisa lo de `main` solo para los tests: apaga las tareas
  agendadas (la alerta de demora, la de mesa sin mozo y la retención), que los tests llaman a mano con un
  reloj de prueba.
- `mvn test` corre todo menos `carga/CargaSprint3IT`, que va aparte con `mvn -Pcarga test` (ver
  `docs/pruebas-de-carga.md`).

## Imagen de Docker

El `Dockerfile` arma la imagen del back en dos etapas: compila el jar con Maven (sin tests, que necesitan
el MySQL) y lo corre con el JRE 21, con un usuario sin privilegios. El perfil y la base no van fijos en la
imagen: se pasan con variables de entorno. Las fotos de los platos van a `/app/imagenes`, que la imagen ya
trae creada con dueño el usuario del contenedor: el compose de la entrega monta ahí un volumen con nombre.

```
docker build -t chitgo-back .
docker run --rm -p 8081:8080 -e SPRING_PROFILES_ACTIVE=dev -e DB_URL=jdbc:mysql://host.docker.internal:3307/chitgo chitgo-back
```

El segundo comando usa el MySQL del `docker-compose.yml` de acá, que sigue siendo solo para programar con
IntelliJ. El compose completo (base, back y front) está en el repo de entrega.

## Reglas del negocio

Los números del negocio no están escritos en el código: salen de `chitgo.reglas` en `application.yml`, que lee
`compartido/aplicacion/ReglasDelNegocio`. Si falta alguno, o falta toda la sección, el back arranca igual con el
valor de hoy. Un valor que no tiene sentido (cero, negativo, una zona que no existe) no lo deja arrancar.

| Propiedad | Qué hace | Por defecto |
|---|---|---|
| `demora-del-pedido` | Un pedido sin aprobar ni rechazar pasa a demorado después de esto (RF-16). Lo usan el `demorado` del `GET` de la cola y el aviso `ALERTA_DEMORA`. Va en segundos enteros. | `180s` |
| `sesion-de-caja` | Cuánto dura la sesión de Caja, sin importar el T del local (RNF-14). | `1h` |
| `sesion-sin-local` | Cuánto dura la sesión del Gerente/Dueño, que no tiene local ni T. | `10m` |
| `vigencia-del-dispositivo` | Cada cuánto el mozo vuelve a entrar con usuario y contraseña: la cookie `chitgo_dispositivo` y su token (RF-13). | `7d` |
| `intentos-para-bloquear` | Intentos fallidos seguidos, de PIN o de contraseña, para quedar bloqueado (RNF-07). | `5` |
| `zona-horaria` | La zona del local: los turnos, las ausencias y la alerta de mesa sin mozo cuentan horas y días de acá, no de UTC. | `America/Argentina/Buenos_Aires` |

- Los tiempos van con su unidad (`s`, `m`, `h`, `d`). Sin unidad, cada uno se lee en la suya: segundos la
  demora, minutos las sesiones y días el dispositivo.
- Se pueden pisar con variables de entorno, como cualquier propiedad de Spring: `CHITGO_REGLAS_INTENTOSPARABLOQUEAR=3`.
- El T de inactividad de Mozo, Cocina y Admin no está acá: es de cada local (`minutos_inactividad_sesion`) y lo
  configura el Admin.
- Se leen al arrancar: para cambiar uno hay que reiniciar el back.

## Datos de prueba (dev)

Con el perfil `dev`, Flyway además de las migraciones de `db/migration` corre
`db/dev/R__datos_de_prueba.sql`. Carga dos locales: **La Esquina**, el de los casos de prueba, y
**El Puerto**, para probar que los datos de un local no se mezclan con los del otro. El perfil por
defecto (`application.yml`) no incluye `db/dev`, así que esto nunca corre en producción.

> **Ojo:** la seed **borra todos los datos de negocio** (todo menos `rol`, `permiso` y `rol_permiso`),
> vuelve los ids a 1 y carga todo de nuevo. Como es una migración repetible (`R__`), Flyway la vuelve
> a aplicar cada vez que cambia el archivo. Cuando eso pasa, se pierden las cuentas y los pedidos que
> hayas probado a mano.

Contraseña de todos los que entran con contraseña: `Chitgo2026!`. Nadie tiene que cambiar la
credencial al entrar.

| Local | Rol | Nombre | Entra con |
|---|---|---|---|
| La Esquina | Gerente/Dueño | Dueño La Esquina | `dueno@laesquina.test` + contraseña |
| La Esquina | Admin | Admin La Esquina | `admin@laesquina.test` + contraseña |
| La Esquina | Mozo | Juan | PIN `1234`, o usuario `juan` + contraseña (mesas 1, 2 y 3) |
| La Esquina | Mozo | Ana | PIN `5678`, o usuario `ana` + contraseña (mesas 3 y 4) |
| La Esquina | Caja | Carla | PIN `2468` |
| La Esquina | Cocina | Hugo | PIN `1357` |
| El Puerto | Gerente/Dueño | Dueño El Puerto | `dueno@elpuerto.test` + contraseña |
| El Puerto | Mozo | Juan | PIN `4321`, o usuario `juan` + contraseña (mesas 1 y 2) |

Las mesas 5 y 6 de La Esquina no tienen mozo, para los casos de `MESA_SIN_MOZO`. Los mozos tienen
turno todos los días de 00:00 a 23:59. No se cargan cuentas, pedidos, avisos, auditoría ni
ausencias: los crea cada caso de prueba. Los tokens de los QR (mesas y staff) están en el
encabezado del SQL.

## Datos de la demo

La semilla de la entrega, con la que se abre Chit&Go la primera vez (ST-28). Con el perfil `demo`, Flyway
además de las migraciones de `db/migration` corre `db/demo/V100__datos_de_la_demo.sql`. Carga cuatro locales
con 20 mesas cada uno, su personal, una carta de verdad y cuentas y pedidos de los 30 días anteriores, para
que los reportes y la auditoría tengan qué mostrar. **Ninguna cuenta queda abierta**: todas las mesas
arrancan libres.

### Cómo se levanta

Va sobre una base **vacía**, nunca sobre la de dev. Con el MySQL del Compose, una vez:

```
docker exec chitgo-mysql mysql -uroot -proot -e "CREATE DATABASE chitgo_demo; GRANT ALL ON chitgo_demo.* TO 'chitgo'@'%';"
```

Y el back con `demo` contra esa base. `COOKIE_SEGURA=false` deja las cookies sin `Secure`, para entrar por
http (también desde el celular, como con `dev`):

```
DB_URL=jdbc:mysql://localhost:3307/chitgo_demo COOKIE_SEGURA=false mvn spring-boot:run -Dspring-boot.run.profiles=demo
```

En PowerShell, las variables van antes: `$env:DB_URL="jdbc:mysql://localhost:3307/chitgo_demo"; $env:COOKIE_SEGURA="false"`.
En Docker, el perfil se pasa con `SPRING_PROFILES_ACTIVE=demo` (ver "Imagen de Docker").

- **Corre una sola vez.** Es una migración versionada: Flyway la aplica en el primer arranque y la anota en
  `flyway_schema_history`. No vuelve a correr al reiniciar el back, y lo que se borre o se cambie desde la app
  no reaparece. Por eso no borra nada al empezar, al revés que la semilla de dev.
- **El freno.** Con `demo`, si la base ya tiene algún local y la V100 no está aplicada, el back no arranca:
  "Esta base ya tiene datos: sacá el perfil demo". Así la semilla nunca cae encima de datos reales.
- **No se combina con `dev`**: `application-demo.yml` no incluye `db/dev`. Los tests y Postman siguen con
  `dev` y la base `chitgo`.
- **Para empezar de cero**, se borra la base y se vuelve a crear (`DROP DATABASE chitgo_demo` y el comando de
  arriba). Hace falta también si se edita la V100 después de aplicada: Flyway falla al validar la suma de
  control. Lo mismo si se suma una migración al esquema: queda por debajo de la V100 y no se aplica.
- **Las fechas son relativas a la carga.** El historial va de ayer a hace 30 días, al mediodía y a la noche:
  los reportes de la última semana muestran algo aunque se levante en diciembre. Hoy arranca vacío. La
  auditoría queda muy adentro de los 6 meses de `RetencionDeAuditoria`.

### Historial

En La Esquina, La Pala y La Colina, cuentas cerradas con su ticket y pedidos de los 30 días anteriores. La
mayoría de los pedidos están servidos; algunos rechazados (`NO_DISPONIBLE`, `PEDIDO_INVALIDO`) y algunos
cancelados (por el cliente, por Caja o al cerrar la cuenta con el pedido en cocina). Cada acción del personal
tiene su fila en la auditoría, la misma que deja el back: `APROBAR_PEDIDO`, `RECHAZAR_PEDIDO`,
`INICIAR_PREPARACION`, `MARCAR_PEDIDO_LISTO`, `SERVIR_PEDIDO`, `CANCELAR_PEDIDO`, `ATENDER_AVISO` y
`CERRAR_CUENTA`. Solo se usan mesas con mozo.

| Local | Cuentas | Pedidos | Filas de auditoría |
|---|---|---|---|
| La Esquina | 104 | 207 | 962 |
| El Puerto | 0 | 0 | 0 |
| Pizzería La Pala | 136 | 250 | 1205 |
| La Colina | 167 | 321 | 1514 |

### Usuarios y URL

Contraseña de todos los que entran con contraseña: `Chitgo2026!`. Nadie tiene que cambiar la credencial al
entrar. El Gerente/Dueño y el Admin entran por `http://localhost:5173/admin/login`. Mozo y Cocina, por la URL del
login del personal del local; Caja, por la misma con `/caja` al final. Los mozos también entran con su usuario
y la contraseña. Los PIN de La Pala y La Colina son el local (3 La Pala, 4 La Colina), el rol (1 Mozo, 2 Caja,
3 Cocina) y el número dentro del rol.

Las URL son las del front de Vite (`http://localhost:5173`). En el repo de entrega cambia el puerto.
La pantalla pública no está acá porque su token no es fijo: cambia cada vez que se recrea la base.

#### La Esquina

Los mismos usuarios, PIN, tokens y platos que la semilla de dev, así sirven los casos de Postman. Suma las mesas
7 a 20, sin mozo, y platos hasta llegar a 30.

Login del personal: `http://localhost:5173/staff/83f39b25-deac-4fde-80cc-4cfdf8117713`

| Rol | Nombre | PIN | Usuario o email |
|---|---|---|---|
| Gerente/Dueño | Dueño La Esquina |  | `dueno@laesquina.test` |
| Admin | Admin La Esquina |  | `admin@laesquina.test` |
| Mozo | Juan | `1234` | `juan` |
| Mozo | Ana | `5678` | `ana` |
| Caja | Carla | `2468` |  |
| Cocina | Hugo | `1357` |  |

<details>
<summary>Las 20 mesas de La Esquina</summary>

| Mesa | Mozo | URL |
|---|---|---|
| 1 | Juan | `http://localhost:5173/mesa/d4964b6b-fdae-4b4f-83e9-1c1e78a21723` |
| 2 | Juan | `http://localhost:5173/mesa/7ac79c59-b48d-4db2-8365-5c6a6565d9f4` |
| 3 | Juan y Ana | `http://localhost:5173/mesa/22f4331e-4464-43b8-a7e2-eea2682b1a40` |
| 4 | Ana | `http://localhost:5173/mesa/f0c89fba-24a4-4cb4-acff-dee757071597` |
| 5 | (sin mozo) | `http://localhost:5173/mesa/c8b58174-70d8-431f-8b8f-b0d3531c8409` |
| 6 | (sin mozo) | `http://localhost:5173/mesa/1a8af780-91b5-4815-a6cb-128a6ef92e59` |
| 7 | (sin mozo) | `http://localhost:5173/mesa/a9101e94-fd2a-470e-8345-7886b098f176` |
| 8 | (sin mozo) | `http://localhost:5173/mesa/9a48f77f-8fdb-42f8-b37e-32bc784b182c` |
| 9 | (sin mozo) | `http://localhost:5173/mesa/3abc56b6-9ca3-4dfd-ada3-d459c148f5f9` |
| 10 | (sin mozo) | `http://localhost:5173/mesa/c6a85b5f-58dd-48ae-bb25-c3c305ecfe54` |
| 11 | (sin mozo) | `http://localhost:5173/mesa/28c32028-7d0d-420f-8368-e08acefa36f9` |
| 12 | (sin mozo) | `http://localhost:5173/mesa/6eacfac2-1905-4e70-b764-763c044d25d9` |
| 13 | (sin mozo) | `http://localhost:5173/mesa/70349c09-0e4c-48f6-80a2-ebae3bae7e79` |
| 14 | (sin mozo) | `http://localhost:5173/mesa/838acc0a-0d60-4222-8a7f-52746eccaa1a` |
| 15 | (sin mozo) | `http://localhost:5173/mesa/1411e744-4d5a-4ede-b705-2ac183ddbd22` |
| 16 | (sin mozo) | `http://localhost:5173/mesa/3ee23e2b-2e7a-4c3d-82ec-81dfedd41299` |
| 17 | (sin mozo) | `http://localhost:5173/mesa/3afc2af3-a049-4389-9086-2dc68144795c` |
| 18 | (sin mozo) | `http://localhost:5173/mesa/ec5122a1-3afe-4992-a5a4-ca8e1c9dfda1` |
| 19 | (sin mozo) | `http://localhost:5173/mesa/55775c6e-e35a-4e1e-aaf4-96f970b7b150` |
| 20 | (sin mozo) | `http://localhost:5173/mesa/63a57323-0271-474b-b38b-3a90fd91bbb6` |

</details>

#### El Puerto

El segundo local de dev, para ver que los datos no se mezclan. Suma las mesas 3 a 20, sin mozo, y platos hasta
llegar a 29. **No tiene historial**: no tiene Caja ni Cocina que aprueben, cocinen y cierren.

Login del personal: `http://localhost:5173/staff/de076a51-1fbd-46f5-98c5-c895ce59a007`

| Rol | Nombre | PIN | Usuario o email |
|---|---|---|---|
| Gerente/Dueño | Dueño El Puerto |  | `dueno@elpuerto.test` |
| Mozo | Juan | `4321` | `juan` |

<details>
<summary>Las 20 mesas de El Puerto</summary>

| Mesa | Mozo | URL |
|---|---|---|
| 1 | Juan | `http://localhost:5173/mesa/ab0124a8-6033-4d73-a1f6-3513140e62f7` |
| 2 | Juan | `http://localhost:5173/mesa/9426856c-793f-405c-bc07-46be50499627` |
| 3 | (sin mozo) | `http://localhost:5173/mesa/596e0328-1822-4e18-90f3-ce192a28b6ba` |
| 4 | (sin mozo) | `http://localhost:5173/mesa/305786ef-06f7-4326-992d-113de2df14cc` |
| 5 | (sin mozo) | `http://localhost:5173/mesa/8199bf98-5cdb-419b-a750-b50ec7a747d9` |
| 6 | (sin mozo) | `http://localhost:5173/mesa/a6bdc286-2bd5-4a69-abd9-9c6cd9815344` |
| 7 | (sin mozo) | `http://localhost:5173/mesa/3dc8cbb1-7709-4feb-b505-11d80a47ada6` |
| 8 | (sin mozo) | `http://localhost:5173/mesa/f336c913-e8c6-417b-930c-13a8b292bd21` |
| 9 | (sin mozo) | `http://localhost:5173/mesa/f6fe3f82-3323-4f13-97d6-814e2dd64c5e` |
| 10 | (sin mozo) | `http://localhost:5173/mesa/0cb0c4e2-35d5-4f1f-b64d-3dc8fd4c609f` |
| 11 | (sin mozo) | `http://localhost:5173/mesa/0fccf298-692c-4346-b644-deeb15e3992d` |
| 12 | (sin mozo) | `http://localhost:5173/mesa/65292bf7-0b67-4564-b34b-2206c59ac8cf` |
| 13 | (sin mozo) | `http://localhost:5173/mesa/a37652f0-ab40-4b8e-9111-882f508152aa` |
| 14 | (sin mozo) | `http://localhost:5173/mesa/a2a75942-b4e5-4411-ae72-597dfdf3cbb2` |
| 15 | (sin mozo) | `http://localhost:5173/mesa/28d5dce2-c7bc-4640-ae45-ab9731c6963a` |
| 16 | (sin mozo) | `http://localhost:5173/mesa/1a8ba11a-2ad4-4d02-ab28-29e3962d418b` |
| 17 | (sin mozo) | `http://localhost:5173/mesa/d84f46a2-44b1-4c22-aafb-95cea9e20ff7` |
| 18 | (sin mozo) | `http://localhost:5173/mesa/67901aaf-4310-4cef-9610-2cbfca2d5dba` |
| 19 | (sin mozo) | `http://localhost:5173/mesa/0014ae65-b9aa-4e32-814f-a98a22587c8d` |
| 20 | (sin mozo) | `http://localhost:5173/mesa/81322aa7-d238-4a73-a80d-3bc1fd0be691` |

</details>

#### Pizzería La Pala

Una pizzería inventada, con 29 platos.

Login del personal: `http://localhost:5173/staff/d7aa3741-af38-40f2-8bfa-3bba2f2d8e99`

| Rol | Nombre | PIN | Usuario o email |
|---|---|---|---|
| Gerente/Dueño | Dueño La Pala |  | `dueno@lapala.test` |
| Admin | Admin La Pala |  | `admin@lapala.test` |
| Caja | Marta | `3201` |  |
| Caja | Nicolás | `3202` |  |
| Cocina | Oscar | `3301` |  |
| Cocina | Paula | `3302` |  |
| Mozo | Bruno | `3101` | `bruno` |
| Mozo | Camila | `3102` | `camila` |
| Mozo | Diego | `3103` | `diego` |
| Mozo | Florencia | `3104` | `florencia` |
| Mozo | Lucas | `3105` | `lucas` |

<details>
<summary>Las 20 mesas de Pizzería La Pala</summary>

| Mesa | Mozo | URL |
|---|---|---|
| 1 | Bruno | `http://localhost:5173/mesa/89e4bbd7-0b91-4d2c-b96b-2d622d37e8df` |
| 2 | Bruno | `http://localhost:5173/mesa/751646c4-e2b4-4d80-808d-b3bc3236ac8b` |
| 3 | Bruno | `http://localhost:5173/mesa/2bd4faff-7588-47f5-a5af-e625904bfc32` |
| 4 | Bruno | `http://localhost:5173/mesa/77e6cf43-c14b-48bc-8a26-4b9b9d3d6c6c` |
| 5 | Camila | `http://localhost:5173/mesa/d64dc4c0-9b17-42cd-952d-0afd9076bab5` |
| 6 | Camila | `http://localhost:5173/mesa/1b1d1ea0-efcd-4899-a805-97e2cad82d52` |
| 7 | Camila | `http://localhost:5173/mesa/678d6095-0a2a-4340-81dc-a5c11273d274` |
| 8 | Camila | `http://localhost:5173/mesa/3dec99d1-9c0f-405d-a46e-447dc671c7eb` |
| 9 | Diego | `http://localhost:5173/mesa/22b15db4-8992-4e5c-93d1-9a213dbb61db` |
| 10 | Diego | `http://localhost:5173/mesa/3ecbbcd8-fad6-4498-aaeb-c418cb92134e` |
| 11 | Diego | `http://localhost:5173/mesa/2898865a-87a7-4126-8135-7d731666bdee` |
| 12 | Diego | `http://localhost:5173/mesa/c613a06d-8442-4625-b08c-f55575d91998` |
| 13 | Florencia | `http://localhost:5173/mesa/14e8bc42-7a92-49f2-89d4-798ce7512cdc` |
| 14 | Florencia | `http://localhost:5173/mesa/578daaab-d04a-49e2-8a05-204268e68fe7` |
| 15 | Florencia y Lucas | `http://localhost:5173/mesa/59d38688-dfee-49a3-85ab-f04546b868f9` |
| 16 | Florencia y Lucas | `http://localhost:5173/mesa/0dd75686-2041-448f-b5f6-268eeb2b9e34` |
| 17 | Lucas | `http://localhost:5173/mesa/a4d076ed-c33c-4441-8d6d-6c320581f36c` |
| 18 | Lucas | `http://localhost:5173/mesa/a69e28f4-efb8-405d-8c87-7d16390b9a18` |
| 19 | (sin mozo) | `http://localhost:5173/mesa/a380fb10-2b94-4c86-a420-8cb1669e1abe` |
| 20 | (sin mozo) | `http://localhost:5173/mesa/36d7a5dc-3a5b-4ed7-99b2-b624994364a8` |

</details>

#### La Colina

Una parrilla real (@lacolinaresto), con su carta entera: 23 categorías y 189 platos, con sus precios. El
personal y la dirección son inventados.

Login del personal: `http://localhost:5173/staff/4eeea779-7b24-4857-909f-55f3f889efc8`

| Rol | Nombre | PIN | Usuario o email |
|---|---|---|---|
| Gerente/Dueño | Dueño La Colina |  | `dueno@lacolina.test` |
| Admin | Admin La Colina |  | `admin@lacolina.test` |
| Caja | Inés | `4201` |  |
| Caja | Julián | `4202` |  |
| Cocina | Ramón | `4301` |  |
| Cocina | Sofía | `4302` |  |
| Mozo | Rocío | `4101` | `rocio` |
| Mozo | Sergio | `4102` | `sergio` |
| Mozo | Tomás | `4103` | `tomas` |
| Mozo | Valeria | `4104` | `valeria` |
| Mozo | Gonzalo | `4105` | `gonzalo` |

<details>
<summary>Las 20 mesas de La Colina</summary>

| Mesa | Mozo | URL |
|---|---|---|
| 1 | Rocío | `http://localhost:5173/mesa/993e499c-556a-42c6-bc4e-75eb0a7be17e` |
| 2 | Rocío | `http://localhost:5173/mesa/cb2f5277-c923-412f-8aae-586dd0e99028` |
| 3 | Rocío | `http://localhost:5173/mesa/72841901-b96d-4300-b0f9-6f7c74aecb2e` |
| 4 | Rocío | `http://localhost:5173/mesa/fa2306e2-8fba-4ef5-8007-ddf91a29ad53` |
| 5 | Sergio | `http://localhost:5173/mesa/77475fef-1303-4791-b23d-d6d99054923e` |
| 6 | Sergio | `http://localhost:5173/mesa/ee37858f-d9a7-48a6-bde4-202a793e16c7` |
| 7 | Sergio | `http://localhost:5173/mesa/1925565e-52c6-45cd-b685-baf9dec99138` |
| 8 | Sergio | `http://localhost:5173/mesa/0681b7e1-9e45-4cd9-81c5-93f521fe6290` |
| 9 | Tomás | `http://localhost:5173/mesa/d5b5bf86-3bf2-420d-8f86-1ba870b2b53c` |
| 10 | Tomás | `http://localhost:5173/mesa/09b86c7d-a193-456e-8c10-cc5cf9175df5` |
| 11 | Tomás | `http://localhost:5173/mesa/ff25c0c1-6aed-408a-b737-3ab5234ced16` |
| 12 | Tomás | `http://localhost:5173/mesa/4a95c79c-0bbf-4379-92de-ac4b9fe17f74` |
| 13 | Valeria | `http://localhost:5173/mesa/f7db499d-d79d-4654-8c02-a720c7196945` |
| 14 | Valeria | `http://localhost:5173/mesa/dc713853-b797-4a2d-aa9a-3874540b1eec` |
| 15 | Valeria y Gonzalo | `http://localhost:5173/mesa/0abd4d55-58f1-419a-bf81-3dfc54d1f58c` |
| 16 | Valeria y Gonzalo | `http://localhost:5173/mesa/d341a48f-75c8-439a-9f9c-4058eccd4197` |
| 17 | Gonzalo | `http://localhost:5173/mesa/6dd2be2a-fb35-4a57-b65a-185dd75c1e0f` |
| 18 | Gonzalo | `http://localhost:5173/mesa/7193926d-66e5-431f-a3d8-3cbf0b785e94` |
| 19 | (sin mozo) | `http://localhost:5173/mesa/f97cab94-c658-4227-b6bc-14da84589803` |
| 20 | (sin mozo) | `http://localhost:5173/mesa/9006e0f8-615b-483c-ace3-2e611e64ebc8` |

</details>

## Alta de un local

En el MVP 1 no hay pantallas para dar de alta un local (decidido el 10/10): se hace con dos comandos
del mismo back, con el perfil `script`. Cada uno corre una vez contra la base de `DB_URL` (por
defecto, la del Compose) y termina. Nunca corren al levantar el back con `dev` ni en los tests. No
hace falta que la base tenga las tablas: el script corre Flyway antes, como el back al arrancar, así
que anda sobre una base recién creada. Se puede correr con Maven o adentro de Docker (ver "Con
Docker").
El primer local de una instalación nueva también se puede crear desde el `.env`, al arrancar el back
(ver "Desde el `.env`", al final de esta sección).

- **`alta-local`** crea, en una sola transacción, al Gerente/Dueño (sin local, con la contraseña
  provisoria y `debe_cambiar_credencial` en TRUE) y el local que lo apunta, con un `token_staff`
  nuevo. Muestra el id del local, el token y la URL del login del personal
  (`<front>/staff/<token>`; el front es `http://localhost:5173`, o lo que diga `URL_FRONT`). El
  email lleva la misma regla que el login y es único en todo el sistema, sin importar las
  mayúsculas: si está repetido o algún dato no sirve, no se guarda nada.
- **`desbloquear-gerente`** vuelve los intentos a 0 y levanta el bloqueo del Gerente/Dueño, que no
  tiene a nadie por encima que lo destrabe (punto 9 del 20/10). Si el email no es de un
  Gerente/Dueño, o no estaba bloqueado, no cambia nada y lo dice.

La contraseña provisoria **no va como argumento**, porque quedaría en el historial de la terminal: el
comando la rechaza. Se lee de la variable `CHITGO_CONTRASENA` y, si no está, se pide por la consola
(dos veces y sin mostrarla). En PowerShell, para cargarla sin que quede en el historial:

```powershell
$env:CHITGO_CONTRASENA = [System.Net.NetworkCredential]::new('', (Read-Host 'Contraseña provisoria' -AsSecureString)).Password
mvn spring-boot:run "-Dspring-boot.run.profiles=script" "-Dspring-boot.run.arguments=alta-local --local='La Plaza' --direccion='Av. Siempre Viva 742' --gerente='Dueño La Plaza' --email=dueno@laplaza.test"
Remove-Item Env:CHITGO_CONTRASENA
```

La dirección es opcional. Para desbloquear (no pide contraseña):

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=script" "-Dspring-boot.run.arguments=desbloquear-gerente --email=dueno@laplaza.test"
```

- Sale con 0 si salió bien (también si no estaba bloqueado), con 1 si no cambió nada por los datos y
  con 2 si el comando está mal escrito.
- El back levanta unos segundos, solo en `127.0.0.1` y en un puerto libre, así que se puede correr con
  el back andando.
- **Flyway:** aplica lo que falte de `db/migration` y no carga ninguna semilla. Si la base ya tiene
  una semilla aplicada (la `R__` de dev o la `V100` de la demo), no falla al validar: el perfil
  ignora las migraciones aplicadas que no están en sus `locations`
  (`spring.flyway.ignore-migration-patterns: "*:missing,*:future"`). Ojo: sobre una base de una
  versión vieja del back, el script también la migra.
- Los dos quedan en la auditoría del local nuevo: `CREAR_LOCAL` (entidad `LOCAL`) y
  `DESBLOQUEAR_GERENTE` (entidad `USUARIO`), con `"origen": "script"`. Como no hay nadie logueado,
  figura el mismo Gerente/Dueño. La auditoría no dice qué persona corrió el script.
- **Límite:** cualquiera que conozca el email del Gerente/Dueño lo puede dejar afuera con 5 intentos,
  y solo se destraba con este comando (lo avisa OWASP; RNF-07 pide el bloqueo hasta que alguien lo
  levante). Si se revisa, la otra opción del 20/10 es un bloqueo temporal solo para él.
- **Ojo en dev:** la seed borra todos los datos de negocio cada vez que cambia el archivo (ver "Datos
  de prueba"), y con ellos los locales creados con el script.
- Si los acentos se ven mal en la consola, es la página de códigos de la terminal: en la base quedan
  bien.

Para borrar a mano un local de prueba recién creado (sin mesas, carta ni empleados todavía), en ese
orden por las claves foráneas:

```sql
START TRANSACTION;
SET @local = (SELECT id FROM local WHERE token_staff = '<token>');
SET @gerente = (SELECT propietario_usuario_id FROM local WHERE id = @local);
DELETE FROM registro_auditoria WHERE local_id = @local OR usuario_id = @gerente;
DELETE FROM local WHERE id = @local;
DELETE FROM usuario WHERE id = @gerente;
COMMIT;
```

### Con Docker

En el repo de entrega no hace falta Maven: el script corre con la misma imagen del back, contra el
MySQL del compose, con `docker compose run` y el perfil `script` (pisa el `SPRING_PROFILES_ACTIVE`
del `.env`). Los argumentos van después del nombre del servicio. Si MySQL no está levantado, `run`
lo levanta y espera su healthcheck. `--rm` borra el contenedor del comando al terminar.

```powershell
docker compose run --rm -e SPRING_PROFILES_ACTIVE=script back alta-local --local="La Plaza" --direccion="Av. Siempre Viva 742" --gerente="Dueño La Plaza" --email=dueno@laplaza.test
docker compose run --rm -e SPRING_PROFILES_ACTIVE=script back desbloquear-gerente --email=dueno@laplaza.test
```

- La contraseña la pide por la consola, dos veces y sin mostrarla, porque `docker compose run` abre
  una terminal. No hace falta `CHITGO_CONTRASENA`.
- Con `-T` (sin terminal) y sin la variable, no la puede pedir: sale con 2 y no guarda nada.
- Las variables `CHITGO_*` del primer local que estén en el `.env` no hacen nada con `script`.
- La base puede estar recién creada: Flyway arma las tablas antes del alta.

### Desde el `.env`

Para una instalación nueva, con la base vacía: se llena el `.env` y se levanta el back, sin correr el
script. Al arrancar, después de Flyway, el back crea el local y su Gerente/Dueño con estas cinco
variables. Lo hace `PrimerLocalDelEntorno`, que no corre con el perfil `script`.

| Variable | Qué es |
|---|---|
| `CHITGO_LOCAL_NOMBRE` | El nombre del local |
| `CHITGO_LOCAL_DIRECCION` | Su dirección |
| `CHITGO_GERENTE_NOMBRE` | El nombre del Gerente/Dueño |
| `CHITGO_GERENTE_EMAIL` | Su email, con la misma regla que el login |
| `CHITGO_GERENTE_CONTRASENA` | Su contraseña provisoria, de 8 a 64 caracteres |

- **Ninguna cargada:** no hace nada. Es lo que pasa en dev, en los tests y en la demo.
- **Las cinco y la base sin locales:** crea el local, como `alta-local`, y deja en el log el nombre
  del local, el email del Gerente/Dueño y la URL del login del personal (`<front>/staff/<token>`, con
  el front de `URL_FRONT`). La contraseña no va al log.
- **Las cinco y la base con algún local:** no crea nada y lo dice en el log. Reiniciar el back no
  duplica el local, y la contraseña del `.env` no pisa la que eligió el Gerente/Dueño.
- **Algunas sí y otras no:** el back no arranca, y el error nombra las que faltan. Van las cinco o
  ninguna (la dirección acá no es opcional).
- **Un dato que no sirve** (email mal escrito o repetido, contraseña de menos de 8 o más de 64
  caracteres): el back no arranca, con el mismo mensaje que da `alta-local`, y no se guarda nada.

La contraseña es **provisoria**: el Gerente/Dueño entra por `/auth/admin/login` con
`debeCambiarCredencial: true` y tiene que elegir la suya antes de hacer otra cosa. Desde ahí, la del
`.env` ya no sirve y se puede borrar. En la auditoría queda un `CREAR_LOCAL` con `"origen": "entorno"`.
Solo arma el primero: los demás locales se crean con `alta-local`.

Para probarlo sin tocar la base `chitgo`, con una base vacía aparte en el MySQL del Compose:

```powershell
docker exec chitgo-mysql mysql -uroot -proot -e "CREATE DATABASE chitgo_limpia; GRANT ALL ON chitgo_limpia.* TO 'chitgo'@'%';"
$env:DB_URL = 'jdbc:mysql://localhost:3307/chitgo_limpia'
$env:COOKIE_SEGURA = 'false'
$env:CHITGO_LOCAL_NOMBRE = 'La Plaza'
# ... y las otras cuatro
mvn spring-boot:run
```

Sin perfil, la cookie sale `Secure` y por http no se puede entrar: por eso va `COOKIE_SEGURA=false`
(el perfil `dev` la apaga solo).

## SuperAdmin experimental

Un prototipo que no es parte del MVP: el rol `SUPERADMIN`, sin local, con solo `local.crear` y
`gerente.desbloquear`. No hereda la operación ni las lecturas de los locales. Ya está en `develop`: la
migración `V10__superadmin_experimental.sql` agrega el rol y los permisos, **sin crear usuarios ni
contraseñas**, y ninguna semilla trae un SuperAdmin. El front todavía no tiene su pantalla.

- `POST /api/v1/superadmin/locales`: alta de local y Gerente; responde 201.
- `POST /api/v1/superadmin/gerentes/desbloquear`: `{email}`; responde 200 con `{resultado}`.
- Login por el endpoint de email existente. La contraseña inicial debe cambiarse; escrituras con CSRF.
- Aprovisionamiento local en perfil `script`: `crear-superadmin --nombre=... --email=...` y
  `desbloquear-superadmin --email=...`. La contraseña se pide por consola o `CHITGO_CONTRASENA`.
- Las dos operaciones HTTP auditan el usuario SuperAdmin real en el local afectado.
- **No aparece en Swagger**: `SuperadminController` lleva `@Hidden` (ST-44), porque sin un SuperAdmin cargado
  no se puede probar. Si entra al MVP, se le saca el `@Hidden` y se le pone un `@Tag`.

Preparación de una base aislada, comandos completos, contratos y colección de Postman:
[SuperAdmin experimental](docs/superadmin-presentacion.md). Ese documento es del 16/11, de cuando el prototipo
estaba en la rama `feature/superadmin`.

## Lo que Swagger no muestra

Para el front y para quien prueba a mano. Los errores salen en ProblemDetail (`application/problem+json`) y el
`detail` se puede mostrar tal cual. Cuando el front tiene que hacer algo distinto según el error, la respuesta
trae un campo `codigo`: se compara el `codigo`, nunca el texto del `detail`.

### Sesión y CSRF

- La sesión del personal es un JWT en la cookie `chitgo_sesion` (HttpOnly, SameSite=Strict). El front no la
  puede leer: para saber quién está logueado llama a `GET /api/v1/auth/sesion`, que da 401 si no hay sesión.
- Públicas: `/api/v1/ping`, `/api/v1/public/**`, los `POST` de login (`/auth/pin`, `/auth/mozo/login`,
  `/auth/admin/login`), `GET /auth/dispositivo`, los pedidos en curso de la pantalla, el handshake de `/ws` y
  las rutas de Swagger. Todo lo demás pide la cookie, que la credencial no sea provisoria (ver "Login y
  primer ingreso") y el permiso del endpoint (ver "Permisos y auditoría"). Sin sesión, 401; sin el permiso,
  403 "No tenés permiso para hacer esto.".
- CSRF: cualquier respuesta deja la cookie `XSRF-TOKEN`, que sí se lee desde JavaScript. Todo `POST`, `PUT`,
  `PATCH` y `DELETE` tiene que mandar su valor en el header `X-XSRF-TOKEN`, también los logins. Sin el
  header, o con otro valor, responde 403. En el front va en un solo lugar: `compartido/api`. La cookie cambia
  en cada respuesta a un request con sesión (también `/auth/sesion`): hay que leerla al mandar cada request,
  no guardarla en una variable.
- Con el perfil `dev` las cookies van sin `Secure`, para probar por http desde el celular con la IP de la
  compu. Fuera de dev, `COOKIE_SEGURA=false` hace lo mismo.

### Login y primer ingreso

- **PIN (Mozo, Caja y Cocina).** El PIN mal suma un intento fallido, y al quinto seguido
  (`intentos-para-bloquear`) responde 423 "Tu usuario está bloqueado…", desde ahí también con el PIN
  correcto. No vence solo: lo levanta el blanqueo de PIN del Admin. Un token de staff que no existe, un
  usuario de otro local, dado de baja o con una ausencia vigente, o un dato mal formado dan 404 o 400 y no
  suman intentos.
- **El mozo, además, cada 7 días** (`vigencia-del-dispositivo`, P-32). Si en ese navegador no tiene la cookie
  `chitgo_dispositivo` vigente, `/auth/pin` responde 401 con `"codigo": "CONTRASENA_REQUERIDA"` sin mirar el
  PIN: el front muestra P-32. `GET /auth/dispositivo` dice si la cookie está (200) o no (204), sin renovar
  nada.
  - `/auth/mozo/login` deja la cookie de dispositivo (HttpOnly, `Path=/api/v1/auth`) y **no abre la sesión**:
    después va el PIN. Los 7 días se cuentan desde la contraseña: el PIN no los renueva y el logout no borra
    la cookie. Hay una por navegador: si otro mozo entra en el mismo celular, la pisa.
  - El 423 se mira antes que la cookie: un mozo bloqueado lo ve aunque no la tenga. En `/auth/mozo/login`, en
    cambio, el bloqueo solo se cuenta con la contraseña correcta (20/10, punto 4): con una incorrecta sale el
    401 de siempre. Bloqueado con la correcta, con la incorrecta y un usuario que no existe tardan lo mismo.
- **Email (Admin y Gerente/Dueño).** 401 "Email o contraseña incorrectos" siempre el mismo, también para el
  bloqueado o dado de baja: acá no hay 423. Al Admin lo desbloquea el Gerente/Dueño; al Gerente/Dueño, el
  comando `desbloquear-gerente` (ver "Alta de un local").
- **Credencial provisoria.** Después de un alta o un blanqueo, el login responde con
  `debeCambiarCredencial: true`. Hasta elegir la suya solo puede usar `POST /auth/credencial`,
  `GET /auth/sesion` y `POST /auth/logout`; todo lo demás da 403 con `"codigo": "CREDENCIAL_PROVISORIA"`.
  - `debeCambiarCredencial` y `contrasenaProvisoria` en `true` es un **primer ingreso**: P-32b (contraseña) y
    P-30 (PIN), que el front manda juntas. Solo `debeCambiarCredencial` en `true` es un **blanqueo de PIN**:
    solo P-30. Los dos salen de la base en cada llamada, no del token.
  - Si algo de `/auth/credencial` falla, no se guarda nada: si al mozo le falla la contraseña, tampoco se
    guarda el PIN. Responde con una cookie de sesión nueva.

### Duración y corte por inactividad

- RNF-14. El token dura T minutos y cada request con sesión lo renueva: la respuesta trae una cookie
  `chitgo_sesion` nueva con T contado desde ahí. A los T minutos sin actividad vence solo y lo próximo da
  401 "No hay una sesión iniciada, o venció.": el front vuelve al login.
- T según el rol: Caja, 60 minutos (`sesion-de-caja`); Mozo, Cocina y Admin, el del local
  (`minutos_inactividad_sesion`, 10 por defecto, que cambia el Admin); el Gerente/Dueño, 10
  (`sesion-sin-local`). Ver "Reglas del negocio".
- No renuevan: las públicas, `GET /auth/sesion` (consultarla no cuenta como actividad), `POST
  /auth/credencial` (deja su propia cookie nueva) y `POST /auth/logout` (la borra). Un login con la cookie
  de otro usuario todavía puesta deja solo la del que entra.
- Cualquier request automático con sesión cuenta como actividad: un polling, el refetch al volver a la
  pestaña, un reintento. Si el front pide algo solo cada tanto, la sesión no se corta nunca. Las
  novedades van por el WebSocket.
- Aviso de Caja a los 55 minutos: el vencimiento se corre con cada request. El front puede reiniciar su
  cuenta en cada respuesta, o leer `expiraEn` de `GET /auth/sesion`, que no renueva.
- No cerrar la sesión ni cambiar de usuario con requests pendientes: una respuesta que llega después del
  logout vuelve a dejar la cookie del anterior.
- La renovación mira la base: un usuario dado de baja da 401 en el próximo request, y uno al que le
  blanquearon la credencial da 403 con `CREDENCIAL_PROVISORIA`.

### Cerrar sesión

- `POST /api/v1/auth/logout` **corta todas las sesiones del usuario**, no solo la de este dispositivo
  (20/10, punto 7): guarda la hora en `usuario.sesion_valida_desde`, y desde ahí cualquier token emitido
  antes da 401. Un mozo con dos celulares los pierde a los dos.
- Volver a entrar enseguida funciona. El logout no borra la cookie de dispositivo del mozo.
- Límites que quedan:
  - Un token emitido en el mismo segundo del logout, pero antes, sigue entrando: la columna guarda segundos
    enteros.
  - **Un WebSocket abierto antes del logout no se corta**: sigue recibiendo eventos hasta que se cierra. Un
    `CONNECT` nuevo con el token viejo sí da error.

### El WebSocket

STOMP en `/ws` (`WebSocketConfig`). El personal se conecta con su cookie de sesión, que el navegador manda en
el handshake; el celular del cliente manda su `tokenSesion` en el frame `CONNECT`, y la pantalla, su
`tokenPantalla`. En cada `SUBSCRIBE` el back controla que el `localId` del topic sea el de la sesión y que el
rol tenga el permiso (`PermisosDeTopic`).

| Destino | Quién lo escucha | Eventos |
|---|---|---|
| `/topic/local/{localId}/caja/pedidos` | Caja (`pedido.aprobar_rechazar`) | `PEDIDO_ENVIADO`, `CUENTA_REABIERTA`, `PEDIDO_CANCELADO`, `PEDIDO_RESUELTO`, `ALERTA_DEMORA`, `CUENTA_SOLICITADA`, `PRIORIDAD_CAMBIADA`, `EN_PREPARACION`, `LISTO`, `CUENTA_CERRADA` |
| `/topic/local/{localId}/cocina/cola` | Cocina (`pedido.cambiar_estado_cocina`) | `PEDIDO_APROBADO`, `PRIORIDAD_CAMBIADA`, `PEDIDO_CANCELADO`, `EN_PREPARACION`, `LISTO`, `SERVIDO` |
| `/topic/local/{localId}/mozo/avisos` | Mozo (`aviso.atender`) | `AVISO_CREADO`, `AVISO_ATENDIDO`, `PEDIDO_LISTO`, `PEDIDO_CANCELADO`, `SERVIDO`, `CUENTA_CERRADA` |
| `/topic/local/{localId}/alertas` | Caja y el Admin | `MESA_SIN_MOZO` |
| `/topic/local/{localId}/pantalla` | La pantalla del salón, con su token | Los pedidos que pasan a `EN_PREPARACION`, `LISTO`, `SERVIDO` o `CANCELADO` |
| `/user/queue/pedido` | Cada celular de la cuenta | `APROBADO`, `RECHAZADO`, `EN_PREPARACION`, `LISTO`, `SERVIDO`, `CANCELADO`, `CUENTA_CERRADA`, `CAMBIO_DE_ANFITRION`, `PLATO_BAJA`, `PLATO_DISPONIBLE` |

Todos los eventos tienen la misma forma (`EventoTiempoReal`), con `null` en lo que no aplica. `mesaId` es el
id de la mesa, no el número que se muestra:

```json
{"tipo": "PEDIDO_RESUELTO", "pedidoId": 12, "mesaId": 1, "cuentaId": null, "platoId": null,
 "estado": "APROBADO", "detalle": null, "ocurridoEn": "2026-10-21T23:03:05Z"}
```

La pantalla recibe una versión corta, `{tipo, pedidoId, estado, ocurridoEn}`, sin mesa ni motivos.

- **Se publican después del commit**: si la transacción se deshace, no sale nada.
- **Los que se pierden no se repiten.** Con el WebSocket caído, o si el back se reinicia, el evento no llega.
  Al conectar o reconectar, el front vuelve a pedir el `GET` de su pantalla: esa es la verdad.
- `PEDIDO_RESUELTO` llega a todas las cajas, también a la que aprobó o rechazó: todas sacan el pedido de la
  cola con él.
- `ALERTA_DEMORA` la manda una tarea que corre cada 5 segundos, **una sola vez por pedido**, cuando pasa los
  3 minutos sin resolverse (a los 180 s todavía no, a los 181 sí, como el `demorado` del `GET` de la cola).
  Puede llegar hasta 5 segundos tarde, y un pedido que ya estaba demorado cuando arrancó el back no la
  recibe: sale `demorado` en el `GET`. Se apaga con `chitgo.alertas.demora.habilitada`.
- `MESA_SIN_MOZO` sale al abrir una cuenta en una mesa sin mozo de turno, y una vez por minuto cuando empieza
  un turno y alguna mesa habilitada del local se queda sin nadie (ver "Reglas por pantalla").
- `AVISO_CREADO` y `PEDIDO_LISTO` también van por Web Push al mozo de la cuenta, si el push está prendido
  y él se suscribió.
- Con `PLATO_BAJA` o `PLATO_DISPONIBLE`, el celular vuelve a pedir la carta, y con `PLATO_BAJA` saca ese
  `platoId` del carrito. Con `CAMBIO_DE_ANFITRION`, cada celular vuelve a pedir su estado.

### Reglas por pantalla

**Caja (HU-07, HU-08 y HU-10).**

- Aprobar y rechazar **no llevan `version`**: el back la toma de la base. Si otra caja lo resolvió en el
  mismo instante, o el cliente lo canceló antes, 409 ("El pedido ya fue resuelto" o "ya fue cancelado"), y el
  pedido sale de la cola.
- **El cierre de cuenta pide confirmación** cuando la cuenta está Abierta (nadie la pidió) o tiene pedidos
  sin servir. Sin `confirmar: true`, responde 409 con `"codigo": "CONFIRMAR_CIERRE"`, `motivos`
  (`NADIE_PIDIO_LA_CUENTA`, `PEDIDOS_SIN_SERVIR` o los dos) y la lista `pedidosSinServir`. Para confirmar se
  manda `confirmar: true` y esos ids en `pedidosACancelar`: si entró otro pedido sin servir que no está en la
  lista, no se cierra nada y vuelve el 409 con la lista de ahora. Se pinta desde `motivos`, no desde el
  `detail`.
- Al cerrar se cancelan los pedidos sin servir de ese momento, con Caja como quien los canceló. El `total` de
  las cuentas por cobrar **suma también lo sin servir**: el ticket puede salir por menos.
- El ticket es JSON y lo imprime el front. Al reimprimirlo, los renglones se arman de nuevo desde los
  pedidos, con el precio de cada pedido: si el nombre de un plato cambió después del cierre, sale el nuevo.
- Un cierre que choca con otra operación (Cocina marca Listo, el cliente manda otro pedido) da 409 y no
  guarda nada: Caja reintenta.

**Carta del Admin (HU-12).**

- **No hay `DELETE` de platos.** Sacar un plato de la carta es apagarlo (ver Disponibilidad): sigue en
  `GET /admin/platos` con `disponible: false`.
- El `PUT` de un plato se manda entero: las etiquetas se reemplazan por las de `etiquetaIds`, y sin el campo
  el plato queda sin etiquetas.
- `imagenUrl` es un link `https://...` o una ruta del front que empieza con `/`, de hasta 255 caracteres.
  `http://` no va (el navegador la bloquea en una página `https`), ni una ruta que empieza con `//`.
- **La foto subida** va en `multipart/form-data`, campo `imagen`: JPEG o PNG (se mira por los primeros bytes,
  no por el nombre), de hasta 3 MB y 6000 px. El back la endereza según el EXIF y la vuelve a codificar, así
  que se guarda sin metadata. Si el plato tenía otra foto subida, la vieja se borra. Se sirve sin sesión en
  `/api/v1/public/imagenes/{nombre}` y va a la carpeta de `IMAGENES_CARPETA`.
- El orden de las categorías se manda con **todas** las del local, una vez cada una. Una categoría con platos,
  contando los fuera de carta, no se borra (409).
- Las etiquetas no distinguen mayúsculas ni tildes: "Sin TACC" y "sín tacc" son la misma (409).
- Los cambios de la carta no se avisan en vivo: el cliente los ve la próxima vez que la carga.

**Empleados (HU-14).**

- Solo se gestionan Mozo, Caja y Cocina. **El Admin no aparece** y su id da 404: nadie se da de baja a sí
  mismo. Al Admin lo crea el Gerente/Dueño.
- La baja es lógica y **un dado de baja es de solo lectura**: editarlo, cambiar sus turnos o mesas, cargarle
  una ausencia o blanquearle el PIN da 409. Su usuario queda ocupado en el local, sin distinguir mayúsculas
  ni tildes ("juan" y "juán" son el mismo).
- El rol, el PIN y la contraseña no se editan: para cambiar de rol, baja y alta; para el PIN, el blanqueo.
- Los turnos y las mesas se mandan enteros: el `PUT` reemplaza la lista. **Un turno cuya hora de fin es
  menor que la de inicio termina al día siguiente** (20:00 a 02:00), y el `dia` es el que empieza. Dos turnos
  que se pisan dan 400 y no se guarda ninguno; uno que cruza la medianoche se controla contra el del día
  siguiente, y el domingo contra el lunes. Las horas vuelven con segundos (`"12:00:00"`).
- **Las ausencias cuentan `desde` y `hasta` incluidos**, con los días del local: el empleado vuelve solo al
  día siguiente de `hasta`. No hay `DELETE`: terminarla es ponerle `hasta`. No se controla que dos se pisen.
- Con una ausencia vigente, el empleado no sale en la lista del login, `/auth/pin` le da el 404 de un dado de
  baja (antes que el bloqueo) y `/auth/mozo/login` el 401 genérico, sin sumar intentos. Una sesión que ya
  estaba abierta no se corta.
- **El blanqueo de PIN** guarda el PIN provisorio, vuelve los intentos a 0, levanta el bloqueo y pone
  `debeCambiarCredencial: true`. No toca `contrasenaProvisoria` ni la cookie de dispositivo del mozo.

**Disponibilidad (HU-09).**

- Apagar un plato y sacarlo de la carta son lo mismo. Lo pueden hacer Caja y el Admin.
- La respuesta del `PATCH` trae los `afectados`: los pedidos del local con ese plato que todavía se pueden
  cancelar (Pendiente y Aprobado). Si Caja acepta cancelarlos, los manda en `POST /api/v1/caja/pedidos/cancelar`
  tal cual; si no, quedan como estaban. Los En preparación siguen en la cocina.
- Mandar el mismo estado que ya tiene no guarda, no audita ni avisa.
- Un pedido que el cliente manda justo mientras se apaga el plato puede no salir en `afectados`: llega a la
  cola con el ítem en `disponible: false` y se rechaza con `NO_DISPONIBLE`.

**Mesas sin mozo (HU-14).**

- Una mesa habilitada está sin mozo cuando ninguno de sus mozos tiene turno ahora, con la hora del local. Una
  ausencia cuenta el día en que empezó el turno.
- Al abrir la cuenta en esa mesa, la cuenta se abre igual y se avisa (`MESA_SIN_MOZO`, con un `Aviso`
  guardado). Al empezar un turno, se avisa una sola vez; si un mozo termina y la mesa se queda sin nadie, no
  sale nada hasta que empiece otro. Si el back está apagado en ese minuto, el aviso se pierde.
- `GET /api/v1/alertas/mesas-sin-mozo` lo recalcula en cada llamada: es la verdad al conectar. Se apaga con
  `chitgo.alertas.mesa-sin-mozo.habilitada`.

**Gerente/Dueño (HU-16).**

- No opera: administra a los Admin de su local y mira los reportes y la auditoría, solo lectura. Su sesión no
  tiene local (`local: null`): el local es el que lo tiene como propietario (`local.propietario_usuario_id`).
  Tiene uno solo en el MVP 1.
- Las rutas `/gerente/...` no necesitan `localId`. Si llega uno que no es el suyo, 404 "El local no existe".
  También entra a `/admin/reportes` y `/admin/auditoria`, pero ahí tiene que mandar `localId`.
- `/gerente/reportes` y `/gerente/auditoria` piden además ser Gerente/Dueño: el Admin recibe 403 "Esta acción
  es del Gerente/Dueño" aunque tenga el permiso.
- El Admin nuevo queda con la contraseña provisoria. Un email repetido da 409, aunque sea de otro local.

## Permisos y auditoría

Para quien arma un endpoint o un Service.

### Pedir un permiso

- Los permisos salen de `permiso` y `rol_permiso` (migración `V2__roles_y_permisos.sql`). Al arrancar, `PermisosPorRolAdapter` los lee y arma en memoria un mapa de rol a permisos. En cada request con sesión, `AutenticadorPorToken` le suma a la sesión una autoridad por cada permiso del rol, con el código tal cual (`pedido.aprobar_rechazar`), además de `ROLE_<rol>`.
- En el endpoint, sobre el método del controlador:

```java
@PreAuthorize("hasAuthority('pedido.aprobar_rechazar')")
```

- Estar logueado no alcanza: sin `@PreAuthorize`, cualquier rol con sesión entra. Cada endpoint nuevo lleva el suyo, con el código copiado de V2: si está mal escrito, nadie entra y el error es un 403 sin explicación.
- Sin el permiso responde 403 con "No tenés permiso para hacer esto."; sin sesión, 401. Ejemplo de prueba: `ControlDePermisosTest`.
- Los permisos se leen una sola vez, al arrancar. Si cambia `rol_permiso` con el back andando, no se entera hasta reiniciar.

### Auditar una acción

- El Service llama al puerto `Auditor` dentro de su propio `@Transactional`:

```java
auditor.registrar(localId, usuarioId, "APROBAR_PEDIDO", "PEDIDO", pedido.getId(),
        Map.of("estado", "PENDIENTE_APROBACION"), Map.of("estado", "APROBADO"));
```

- Los valores anterior y nuevo pueden ser un DTO o un `Map`, y se guardan como JSON. En un alta el anterior va `null`, y queda `NULL` en la base. `entidadId` también puede ser `null`.
- Va en la misma transacción que la acción. Sin transacción abierta falla y no guarda nada, y si falla la escritura del registro la acción tampoco se guarda (CP-33-03, todavía sin confirmar con el grupo).
- El `localId` lo pasa quien llama y no sale de la sesión: el Gerente/Dueño no tiene local, y en HU-16 va el del Admin afectado.
- No se audita lo que hace el cliente anónimo, ni los ingresos y bloqueos.
- Nadie edita ni borra un registro desde la aplicación: el repositorio solo guarda y lee.

## Cancelar un pedido

Para quien arma un Service que cancela (la cancelación en bloque de HU-09, el cierre de cuenta de HU-10).
Hay una sola forma, en el dominio: `pedido.cancelar(origen, usuarioId, ahora)`. Cada `OrigenDeCancelacion`
dice desde qué estados puede cancelar:

| Origen | Pendiente | Aprobado | En preparación | Listo | Servido, Rechazado, Cancelado |
|---|---|---|---|---|---|
| `CLIENTE` | sí | no | no | no | no |
| `CAJA` | sí | sí | no | no | no |
| `CIERRE_DE_CUENTA` | sí | sí | sí | sí | no |

- Guarda `CANCELADO`, `canceladoEn` y `canceladoPorUsuarioId`. Con `CLIENTE` el usuario va en `null` (así se
  sabe que canceló el cliente); con `CAJA` y `CIERRE_DE_CUENTA` es obligatorio. Pasarlo mal es un error de
  programación y da `IllegalArgumentException`, no un 4xx.
- Desde un estado que el origen no acepta, `ReglaDeNegocioException` (409), y el pedido no cambia. Con
  `CLIENTE` el `detail` es el de HU-02 (por ejemplo "El pedido ya fue aprobado. Si necesitás cambiarlo, llamá
  al mozo."). Con `CAJA` y `CIERRE_DE_CUENTA`: "El pedido ya fue cancelado", "El pedido ya se está
  preparando y no se puede cancelar" (solo `CAJA`) o "El pedido ya no se puede cancelar".
- El origen no se guarda en `pedido`: va en la auditoría que haga el Service.
- `cancelar` no guarda, no audita ni publica: eso lo hace el Service, dentro de su transacción, como
  `CancelarPedidoService` (guardar y pasar el choque del `@Version` a 409) y `ResolverPedidoService`
  (auditar y publicar).
- `cancelarPorCliente(ahora)` sigue estando y es `cancelar(CLIENTE, null, ahora)`.

## Inyección SQL (RNF-15)

Todas las consultas usan parámetros: JPQL con parámetros con nombre (`:localId`) o métodos derivados de
Spring Data, una única consulta nativa (`SuscripcionPushJpaRepository`) también con nombres, y el JDBC de la
auditoría y los reportes, donde el `WHERE` se arma con `StringBuilder` pero cada pedazo es fijo y los datos
entran como `:param`. Ninguna concatena un dato del usuario, y ningún `ORDER BY` ni nombre de columna sale
del pedido. Un error de base que el back no espera sale por el `/error` de Spring con `message` y
`stacktrace` en `never` (el valor por defecto), así que la respuesta no filtra SQL. La revisión completa de
las consultas está en la ST-25 (pruebas de inyección SQL).

### Los tests

Con el Compose levantado:

```
mvn test -Dtest=InyeccionSqlTest
mvn test -Dtest=ErroresDeLaBaseTest
```

`InyeccionSqlTest` mete las entradas maliciosas en cada campo de texto y filtro, y comprueba que se guardan
tal cual cuando son un dato, que no hay un 500 ni detalle de SQL en la respuesta y que la base cambia solo en
lo esperado. `ErroresDeLaBaseTest` fuerza un error de MySQL y comprueba que el SQL no llega a la respuesta.

### El escaneo con sqlmap

En la ST-25 se corrió sqlmap contra el back en `localhost`, con `dev` y la base del Compose, sobre seis
endpoints (los logins del Admin y del mozo, el alta de plato y de empleado, el staff del QR y la auditoría),
con `--level 2 --risk 1 --dbms=mysql`: el riesgo 1 evita los payloads `OR` que podrían cambiar toda una
tabla. Ningún parámetro resultó inyectable. El
armado (el generador de los requests con cookies frescas y el backup de la base) quedó en `target/`, que git
ignora, así que **no está en el repo**: para repetirlo hay que armarlo de nuevo. Nunca contra otra máquina.

## Otros documentos

En `docs/`:

| Archivo | Qué tiene |
|---|---|
| `postman/` | Las colecciones de Postman del Sprint 3 y del SuperAdmin, con su README |
| `pruebas-de-carga.md` y `resultados-carga-sprint3.json` | La prueba de carga del Sprint 3 (`mvn -Pcarga test`) y su resultado |
| `sprint-2-german.md` y `sprint-3-german.md` | Los contratos y las decisiones de las tareas de German de esos sprints, como quedaron en su momento. Lo vigente de los endpoints está en Swagger |
| `superadmin-presentacion.md` y `superadmin-analisis.md` | El prototipo del SuperAdmin y el análisis previo |

## Ramas

`main` estable, `develop` en desarrollo, `feature/...` o `fix/...` por tarea. PR a `develop`, lo revisa otro.
