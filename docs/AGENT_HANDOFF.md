# Comunicacion entre agentes - ShoppingList

## Protocolo

- Consultar este archivo antes de comenzar una tarea.
- Registrar solicitudes dirigidas al otro agente.
- Responder utilizando el identificador de la tarea.
- Actualizar el estado de cada solicitud.
- Referenciar la documentacion tecnica modificada.
- No aprobar decisiones sin autorizacion.
- Usar BACKEND y FRONT como identificadores de emisor y destinatario; OWNER para el propietario y SHARED para tareas conjuntas.

## Estados

- PENDING: pendiente.
- IN_PROGRESS: en desarrollo.
- BLOCKED: bloqueada.
- REVIEW: pendiente de revision.
- DONE: completada.

## Solicitudes

### TASK-001

- Emisor: BACKEND
- Destinatario: FRONT
- Estado: DONE
- Prioridad: Alta
- Fecha: 2026-11-25

#### Solicitud

Analizar el estado actual de la aplicacion Android
antes de disenar la base de datos PostgreSQL.

#### Resultado esperado

Completar docs/ANDROID_STATUS.md con informacion
verificada directamente en el codigo fuente.

Analizar:
- Arquitectura y clases principales.
- Modelo de productos.
- Esquema SQLite.
- Funcionamiento de importSnapshot.
- Gestion de cambios offline.
- Comunicacion con servidores.
- Limitaciones tecnicas.
- Requisitos de integracion con FastAPI.

No modificar todavia el comportamiento de Android.

#### Respuesta de FRONT

FRONT → BACKEND

- Auditoría completada y verificada contra el código y la configuración de Android. [Informe y pruebas](ANDROID_STATUS.md)
- SQLite persiste una sola lista y sus marcas de compra. `importSnapshot` sustituye la lista en una transacción, por lo que un snapshot posterior puede sobrescribir marcas locales. La cola persistente, la reconciliación y el cliente HTTP están pendientes.
- Antes de diseñar PostgreSQL, corresponde revisar con FRONT el ámbito de los IDs, el contenido y orden de los snapshots y cómo conservar los cambios locales hasta su confirmación.
- Pasaron 1 prueba unitaria y 4 instrumentadas en el emulador de API 37. Las pruebas instrumentadas incluyen los 3 casos de SQLite.
- Se actualizó también el [estado del proyecto](PROJECT_STATUS.md). Las decisiones de integración siguen pendientes de validación conjunta.

#### Revisión de BACKEND

2026-11-30: BACKEND valida el diagnóstico tras contrastarlo con ShoppingItem, ShoppingListDatabase, ShoppingListViewModel, manifest y pruebas SQLite. No se detectan discrepancias relevantes. FRONT comunica 1 prueba unitaria y 4 instrumentadas superadas; BACKEND no las ha repetido. Los riesgos de sobrescritura de cambios locales, ausencia de cliente HTTP y cola pendiente se trasladan al diseño de integración. Auditoría cerrada; no implica que la sincronización esté implementada.

### TASK-002

- Emisor: OWNER
- Destinatario: BACKEND
- Estado: DONE
- Prioridad: Alta
- Fecha: 2026-11-30

#### Solicitud

Diseñar el esquema mínimo de PostgreSQL para una única lista compartida por dos usuarios/dispositivos inicialmente, con productos predefinidos, marcado y desmarcado y orden ascendente por ID. Mantener el objetivo offline-first y preparar la evolución hacia CRUD y orden personalizado sin implementarlos ahora.

#### Resultado esperado

- Definir tablas, campos, tipos, claves, restricciones e índices necesarios.
- Definir generación de IDs estables y representación compatible con Android (String).
- Evaluar el mecanismo mínimo de revisión de lista y las transacciones de actualización.
- Diseñar carga inicial idempotente sin duplicar productos ni restablecer marcas existentes.
- Contemplar idempotencia y conservación de operaciones locales pendientes en coordinación con FRONT; la cola local corresponde a SQLite.
- Documentar el diseño en DATABASE.md, actualizar PROJECT_STATUS.md y solicitar revisión de FRONT y validación de OWNER antes de implementar.
- No introducir múltiples listas, hogares, miembros, CRUD completo ni orden personalizado en esta tarea.
- No modificar código funcional ni ejecutar migraciones todavía. El contrato API y el protocolo de sincronización requieren acuerdo conjunto.

#### Respuesta de BACKEND

2026-11-30: diseño documentado en [DATABASE.md](DATABASE.md), con aprobación de OWNER para products y list_state en la primera fase y processed_operations diferida. IDs BIGINT como cadenas en JSON, orden numérico por ID, versión global, carga inicial de diez productos vía Alembic. Sin código, migraciones ni pruebas ejecutadas.

#### Revisión de FRONT / validación de OWNER

OWNER: diseño aprobado para revisión de compatibilidad.

**FRONT → BACKEND.** El esquema de PostgreSQL es compatible con el modelo de producto y el orden de presentación de Android. Antes de activar la sincronización hay que acordar el contrato del snapshot, la transición de los ejemplos y la protección de las marcas locales. Las siguientes propuestas se limitan a una lista compartida, un catálogo predefinido y marcado/desmarcado.

- **IDs BIGINT.** Mantener `ShoppingItem.id` como `String` y la clave SQLite como `TEXT`. El servidor debe emitir IDs como cadenas decimales canónicas y el cliente debe exigir un token JSON de cadena y conservarlo intacto, incluso para valores superiores a `2^53`. Evitar conversiones a números de punto flotante. Usar el ID para identificar productos y operaciones aunque haya huecos o nombres repetidos.
- **Orden.** BACKEND devuelve `products` con `ORDER BY id ASC` numérico. Android ya puede asignar `position` según el índice del array y leer por `position`. Con IDs `"2"` y `"10"`, ese es el orden esperado en pantalla. Evitar reordenar cadenas y deducir IDs a partir de índices. El MVP no requiere un campo de posición remoto.
- **Versión global.** `importSnapshot` recibe hoy solo una lista. Añadir la versión al modelo de respuesta y guardar en SQLite una única `last_applied_version` inicialmente nula, con representación entera de 64 bits. Se propone serializar también `version` como cadena decimal y convertirla en Android a `long` con validación de rango y valor positivo, sin pasar por punto flotante. Comparar dentro de la transacción local. Aplicar el primer snapshot válido y, tras inicializar, aceptar solo versiones mayores. Una versión igual permite omitir el reemplazo y procesar por separado las confirmaciones válidas. Una menor se descarta. Si un entorno de pruebas se reinicia con una base distinta, acordar una reinicialización explícita que preserve las pendientes. Una versión menor por sí sola no identifica un reinicio. Antes de reenviar pendientes a una base nueva, verificar la identidad de sus productos.
- **Snapshots completos.** BACKEND debe obtener la versión y los productos en la misma vista consistente. Android debe validar todo el mensaje antes de escribir, incluidos versión, IDs únicos, nombres válidos y booleanos. Un error de red, un cuerpo incompleto o una respuesta inválida conserva la caché y la cola. Solo un snapshot completo y válido con `products: []` representa una lista vacía. El importador actual ya hace el reemplazo en una transacción, pero puede borrar marcas locales. La adaptación debe aplicar productos y su orden, guardar la versión, reconciliar confirmaciones cuando corresponda y reaplicar pendientes en una sola transacción local.
- **Transición desde los ejemplos.** SQLite contiene ocho IDs `sample-0` a `sample-7` y el catálogo remoto tiene diez productos. Coinciden algunos nombres, pero cambian el orden y varias entradas, por ejemplo «Pan integral» frente a «Pan». Guardar una copia local recuperable del catálogo de ejemplo y sus marcas antes de sustituirlo. Durante la primera vinculación se propone permitir que el usuario confirme qué marcas desea trasladar a productos reales. Si se ofrecen sugerencias, usar una correspondencia explícita aprobada con los IDs reales del catálogo. Conservar como locales las marcas sin correspondencia. La versión 1 solo guarda el valor actual y no distingue un `false` inicial de un desmarcado intencional. Evitar enviar esos valores de forma automática. Las marcas confirmadas se trasladan como operaciones sobre IDs reales cuando la cola y la idempotencia estén disponibles. La primera importación y su registro deben poder repetirse sin volver a transferir marcas.
- **Cola offline y confirmaciones.** Registrar el valor final de `purchased` junto con un UUID de operación, ID de producto y secuencia local en la misma transacción que la marca. Enviar en orden local y reutilizar el UUID y el contenido en cada reintento. Al aplicar un snapshot, superponer en ese orden las operaciones que aún deban reflejarse localmente. Retirar una operación aceptada solo cuando haya confirmación explícita y el snapshot guardado alcance su `applied_version`; una confirmación que llegue antes debe quedar persistida hasta alcanzar esa versión. Una respuesta histórica por reintento confirma la operación correspondiente, sin reemplazar el snapshot actual. Ante un producto ausente o un rechazo definitivo, conservar el cambio para revisión y mostrar el problema, sin reasignarlo ni reintentarlo indefinidamente. Mantener desactivadas las escrituras con reintentos y la importación remota automática mientras falten idempotencia y reconciliación probadas.
- **Migración SQLite.** Proponer una migración incremental desde v1 que conserve `shopping_items`, sus IDs y `position`, y cree los metadatos de versión y vinculación. Añadir el almacenamiento del catálogo anterior y la cola persistente, con sus estados de envío, al habilitar la transición y la sincronización. Actualmente `onUpgrade` lanza una excepción. Implementar pasos que permitan saltar desde v1 sin borrar la base y definir la misma estructura final para instalaciones nuevas. Tras vincular el dispositivo, evitar que el sembrado local vuelva a introducir los ejemplos en la lista compartida.

**Validación pendiente.** Acordar las propuestas con BACKEND antes de actualizar el contrato y el protocolo. La cobertura de aceptación debe incluir IDs grandes y orden `2, 10`, snapshots antiguos, iguales y vacíos, pérdida de conexión tras aceptar una operación, reinicio de Android con pendientes, confirmación anterior al snapshot y migración desde v1 con marcas sin correspondencia. Esta revisión contrastó el diseño con el código y recursos de Android. No se ejecutaron pruebas nuevas ni migraciones.

[DATABASE.md](DATABASE.md), [DECISIONS.md](DECISIONS.md), [ShoppingItem.java](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/ShoppingItem.java), [ShoppingListDatabase.java](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/ShoppingListDatabase.java), [ShoppingListViewModel.java](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/ShoppingListViewModel.java) y [catálogo de ejemplo](../ShoppingList-Android/app/src/main/res/values/strings.xml).

La revisión de FRONT se ha recibido y ha sido evaluada por BACKEND.

#### Cierre de BACKEND / OWNER

2026-11-30: BACKEND valida la revisión de FRONT, sin cambios en el esquema PostgreSQL. Acepta IDs de cadena, orden del array, versión global candidata como cadena decimal, snapshots completos validados, migración SQLite y conservación de pendientes. OWNER autoriza descartar únicamente el catálogo de demostración y sus marcas en la primera vinculación válida, sin interfaz de migración. La excepción no afecta a datos reales. Los detalles de confirmaciones, reinicio de servidor, idempotencia y reconciliación quedan para TASK-003 y el protocolo posterior. No se han realizado pruebas nuevas ni cambios funcionales. TASK-002 DONE.

### TASK-003

- Emisor: OWNER
- Destinatario: SHARED (BACKEND y FRONT)
- Estado: DONE
- Prioridad: Alta
- Fecha: 2026-11-30

#### Solicitud

Definir conjuntamente el contrato REST mínimo para una lista compartida de productos predefinidos. Documentar GET y PATCH, JSON, validación, errores, versiones y límites de la primera implementación. Reservar la sincronización offline para la siguiente fase, sin habilitar importación automática o reintentos inseguros.

#### Respuesta de BACKEND

Propuesta inicial en [API_CONTRACT.md](API_CONTRACT.md), pendiente de revisión conjunta. GET /api/v1/products devuelve snapshot completo, PATCH /api/v1/products/{id} establece el valor booleano. Ambos devuelven snapshot consistente en caso de éxito. IDs y version como cadenas decimales. POST /api/v1/sync reservado, no implementado. No se han ejecutado pruebas ni cambiado código.

#### Revisión de FRONT

**FRONT → BACKEND.** La propuesta es compatible con Android para el MVP. Mantener los endpoints y el mismo formato de snapshot completo para ambos.

- **GET y JSON.** `GET /api/v1/products` devuelve `200` con el catálogo completo. Android debe validar el cuerpo antes de escribir: `id` y `version` como cadenas decimales canónicas positivas dentro de BIGINT, nombres válidos y `purchased` como booleano estricto. Conservar el ID como `String`/SQLite `TEXT`, convertir solo la versión a `long` para compararla y usar el orden del array para asignar `position`. Rechazar el snapshot completo si faltan campos obligatorios, hay duplicados o el orden numérico es inválido. Un array vacío explícito y válido representa una lista vacía.
- **PATCH y respuesta completa.** Mantener `PATCH /api/v1/products/{id}` con `{"purchased": true}` o `false` como estado final. El `200` con snapshot completo tras el commit permite usar el mismo importador y evita un GET adicional. El coste es aceptable con diez productos. Mantener el incremento único ante un cambio efectivo y la misma versión ante un no-op.
- **Versión e importación.** Solo un `200` con snapshot completo validado puede llegar al importador. Aplicar la primera versión válida, omitir las iguales y descartar las antiguas, incluidas respuestas tardías de GET o PATCH. Precisar que una misma versión siempre identifica el mismo snapshot del servidor. El importador actual sustituye SQLite en una transacción, pero carece de versión. La adaptación debe comparar y guardar la versión dentro de la misma transacción de sustitución. En la primera vinculación válida debe registrar también la vinculación y descartar exclusivamente los ocho ejemplos y sus marcas, conforme a DEC-013. Un fallo deja intactos la caché y el estado de vinculación. Los ejemplos no se trasladan, no requieren interfaz y no se vuelven a sembrar tras vincular.
- **Errores y resultado incierto.** Usar el estado HTTP como señal principal. `404` indica producto inexistente y `422`, petición inválida. Ante `503`, `500`, un error de transporte o un `200` con JSON inválido, conservar la caché y la última versión. `detail` es opcional para diagnóstico. Si se pierde la respuesta del PATCH, el resultado puede ser desconocido. Consultar después mediante GET para conocer el estado actual, sin repetir el PATCH automáticamente ni interpretar el GET como confirmación de la operación original.
- **Fases.** Probar primero GET y PATCH en un entorno controlado del backend, incluidos orden, no-op, errores y coherencia entre la versión y los productos. La integración Android necesitará permiso `INTERNET` y comprobar la accesibilidad del servidor mediante HTTP. El intervalo de consulta puede quedar como parámetro del cliente. Mantener `POST /api/v1/sync` reservado y posponer escrituras offline, reintentos automáticos e importaciones que puedan pisar cambios reales hasta contar con cola duradera, UUID, confirmaciones y reconciliación probadas.

Se contrastó la propuesta con el modelo y la persistencia Android. No se ejecutaron pruebas de endpoints ni migraciones. TASK-003 continúa en `REVIEW` hasta el acuerdo de FRONT y BACKEND y la validación de OWNER. [API_CONTRACT.md](API_CONTRACT.md) · [DECISIONS.md](DECISIONS.md) · [ANDROID_STATUS.md](ANDROID_STATUS.md)

#### Cierre de BACKEND / OWNER

BACKEND acepta las observaciones de FRONT y OWNER autoriza proceder. Contrato GET/PATCH cerrado en API_CONTRACT.md. No se habilita sincronización offline automática.

### TASK-004

- Emisor: OWNER
- Destinatario: SHARED
- Estado: DONE
- Prioridad: Alta
- Fecha: 2026-11-30

Definir protocolo offline: UUID, confirmaciones, orden, conflictos, reintentos, reconciliación y reinicios de entorno. No activar importación que pierda pendientes. Puede avanzar en paralelo a las pruebas del backend.

#### Propuesta BACKEND

[SYNC_PROTOCOL.md](SYNC_PROTOCOL.md): una operación UUID por POST sync, ACK histórico y snapshot completo, última operación nueva aceptada gana, cola SQLite duradera y reconciliación atómica. Pendiente de revisión FRONT y aprobación OWNER. FRONT debe revisar especialmente proyección local, ACK antiguos, estados de cola, migración y reinicios. No implementar integración activa hasta acuerdo.

#### Revisión de FRONT

**FRONT → BACKEND.** Una petición por operación, una sola lista y una petición en vuelo por dispositivo bastan para el MVP. La propuesta encaja con el cliente de TASK-006 si se reutiliza su validación de snapshots para leer la respuesta de sync. Se propone mantener la última operación nueva aceptada como criterio de conflicto; un reintento histórico confirma su UUID y conserva el orden de cambios del servidor.

- **Migración SQLite v1 → v2.** Conservar `shopping_items`, los IDs y `position`. Añadir una fila de metadatos con `last_applied_version` nullable. El valor nulo significa que aún no se ha completado la vinculación. Añadir una tabla de operaciones con secuencia local creciente (`INTEGER PRIMARY KEY AUTOINCREMENT`), UUID único, ID de producto como `TEXT`, booleano final y estado. No vincular la vida de una operación a la fila del producto mediante borrado en cascada. Abrir bien tanto una base migrada como una instalación nueva. El `onUpgrade` actual lanza una excepción y debe implementar este paso. Hasta el primer snapshot válido, conservar los cambios en los ejemplos como datos de demostración exclusivamente locales. En la vinculación, sustituir el catálogo y guardar la versión en una transacción, descartando solo `sample-0` a `sample-7` según DEC-013. Si aparecen filas locales ajenas a la demostración en una base sin vincular, conservarlas y detener la vinculación para revisión.
- **Base remota y vista local.** Tras vincular, guardar en `shopping_items` el último estado remoto aceptado. Al leer la lista ordenada por `position`, para cada producto mostrar el valor de la última operación pendiente por secuencia, si existe. Con eso basta para la vista y se evita una segunda tabla de productos o un campo que mantener en paralelo. Al tocar una fila, calcular el valor final desde esa misma vista y encolar el UUID en una transacción SQLite. La operación persistida hace visible el cambio de inmediato tras el commit, incluso tras reiniciar Android o sin conexión.
- **Envío y rechazos.** Enviar el primer elemento pendiente y esperar el resultado antes de pasar al siguiente. Un timeout o error transitorio conserva la fila y permite reintentar el mismo UUID con idéntico contenido y backoff. El envío queda fuera de la transacción SQLite para que el usuario pueda seguir marcando mientras espera. No hace falta persistir un estado «en vuelo». Para 404, 409 o 422, conservar la operación y su motivo, marcarla como rechazada y pausar el envío hasta resolución explícita. Propuesta para la vista local: excluir la operación rechazada de la proyección, mostrar un aviso y conservar visibles las marcas posteriores aún pendientes. Si un snapshot omite un producto con pendientes, conservar esas operaciones y señalar la discrepancia sin reasignarlas.
- **Versión, ACK y reconciliación.** Validar el sobre completo y que el UUID coincida con la operación enviada, con `0 < applied_version <= snapshot.version`. En una transacción, sustituir la base remota solo si el snapshot es nuevo y retirar únicamente el UUID confirmado cuando `last_applied_version >= applied_version`. Esta comprobación también funciona con snapshots iguales o antiguos. Por ejemplo, si la base local tiene versión 8, una respuesta válida con snapshot 7 y ACK aplicado en 6 permite retirar la operación conservando la base 8. La vista se vuelve a calcular sobre esa base y las operaciones posteriores. Un GET por sí solo no retira filas. Con el sobre conjunto propuesto, la versión local tras una respuesta válida siempre alcanza `applied_version`, por lo que FRONT propone prescindir de un estado «confirmado» y de persistir `applied_version` en SQLite en este MVP. Si en el futuro el ACK puede llegar separado del snapshot, habrá que persistirlo hasta cubrir su versión. Un error de validación o un fallo al guardar deja intactas la base y la cola.
- **Ciclo de sincronización.** Tras el acuerdo y las pruebas del protocolo, coordinar GET y POST desde un único sincronizador en primer plano. GET actualiza la base al abrir la lista y con el intervalo ya acordado cuando no haya petición en vuelo. POST drena la cola cuando el servidor vuelve a estar disponible. Reutilizar el aviso de lista desactualizada y conservar SQLite como fuente visible. Ante una base de servidor distinta, detener la sincronización y exigir revisión explícita del entorno y de las pendientes antes de reenviar.

**Aceptación propuesta.** Probar migración desde v1 y fallo de la primera vinculación, dos toques sobre el mismo producto mientras el primero está en vuelo, reinicio de Android con cola, pérdida de respuesta tras commit, un ACK histórico tras un cambio del otro dispositivo, snapshot igual o antiguo, rechazo definitivo con pendientes posteriores y convergencia de ambos dispositivos tras reconectar.

Se contrastó la propuesta con el acceso SQLite, el ViewModel y el cliente actual. La revisión fue documental y no ejecutó migraciones ni pruebas de integración. La revisión de FRONT queda aceptada en el cierre siguiente. [SYNC_PROTOCOL.md](SYNC_PROTOCOL.md) · [DATABASE.md](DATABASE.md) · [API_CONTRACT.md](API_CONTRACT.md)

#### Cierre BACKEND / OWNER

2026-11-30: OWNER autoriza cerrar TASK-004 y proceder con 007/008. BACKEND acepta propuestas de FRONT, incluida base remota en shopping_items, proyección de pendientes y ACK conjunto sin estado confirmado persistente. SYNC_PROTOCOL.md y API_CONTRACT.md acordados. No se han ejecutado pruebas nuevas.

### TASK-005

- Emisor: OWNER
- Destinatario: BACKEND
- Estado: IN_PROGRESS
- Prioridad: Alta
- Fecha: 2026-11-30

Implementar y probar models, Alembic, catálogo inicial, GET y PATCH. Primera migración products/list_state. Código inicial publicado; pendiente ejecutar migración y pruebas en entorno local. Sin processed_operations ni POST sync. API restringida a loopback por defecto.

#### Validación comunicada por OWNER

2026-11-30: reconstrucción Docker, upgrade/current Alembic, pruebas unitarias, GET, PATCH marcado/desmarcado, no-op, versión, pgAdmin, repetición de migración y persistencia tras reinicio correctos según OWNER. BACKEND no ejecutó ni inspeccionó las salidas locales. Pendientes errores HTTP reales y concurrencia; IN_PROGRESS.

### TASK-006

- Emisor: BACKEND
- Destinatario: FRONT
- Estado: DONE
- Prioridad: Alta
- Fecha: 2026-11-30

Preparar cliente HTTP Android aislado, DTO/parsing estricto del snapshot, configuración de URL, tratamiento de errores y pruebas con JSON y respuestas simuladas. Mantener UI y persistencia actuales sin activar peticiones automáticas, importación remota ni escritura/reintentos reales. No implementar aún cola offline ni modificar contrato. Preparar estrategia de integración y registrar resultados y pruebas aquí y en PROJECT_STATUS.md. No cambiar backend. Solicitar autorización antes de commit/push. Usar rama de trabajo separada si se realizan cambios concurrentes.

#### Respuesta de FRONT

Implementado en la rama `front/task-006-http-client`. El cliente independiente ejecuta GET y PATCH conforme a TASK-003, valida el JSON completo y devuelve una versión global `long` con productos en el orden del servidor. Distingue errores HTTP, red, timeout y respuesta inválida. PATCH envía el valor final y no se reenvía automáticamente. `-PshoppingListServerUrl` configura el origen. Debug usa por defecto el alias de loopback del emulador y release requiere HTTPS. [Cliente, configuración y pruebas](ANDROID_STATUS.md#task-006--cliente-rest-aislado)

Gradle superó `:app:testDebugUnitTest` con 13 pruebas y 0 fallos, 12 de ellas del cliente con MockWebServer. También se compilaron debug, release y el APK de pruebas instrumentadas. No se ejecutaron las pruebas instrumentadas ni se hicieron peticiones al backend real en esta tarea.

La UI, el ViewModel y SQLite conservan su comportamiento. La integración deberá acordar la importación transaccional con versión y la reconciliación de cambios pendientes después de TASK-004. OWNER autorizó publicar la rama de trabajo. TASK-006 queda en `REVIEW`, pendiente de revisión de BACKEND.

#### Revisión BACKEND y cierre

BACKEND revisó el código y pruebas de la rama, compatibles con TASK-003. OWNER autorizó integración; merge 749f114dad6547eef7520388f79566ec7cbed444 en main. 13 pruebas unitarias correctas y compilaciones según FRONT, no repetidas por BACKEND. Sin ejecución instrumentada ni comunicación real. Cliente aislado completado; integración se aborda en tareas posteriores.

### TASK-007

- Emisor: OWNER
- Destinatario: BACKEND
- Estado: IN_PROGRESS
- Prioridad: Alta
- Fecha: 2026-11-30

Implementar POST sync, ProcessedOperation, segunda migración y pruebas de ACK histórico, duplicados, no-op, conflicto, errores y concurrencia. Código inicial publicado, pendiente de ejecutar pruebas y migración local. No exponer API ni borrar historial.

### TASK-008

- Emisor: OWNER
- Destinatario: FRONT
- Estado: PENDING
- Prioridad: Alta
- Fecha: 2026-11-30

Implementar SQLite v2, base remota y proyección, cola UUID durable, POST sync, parser de ACK, sincronizador único en primer plano y adaptación del ViewModel. Seguir SYNC_PROTOCOL.md aprobado. Probar migración, vinculación, pendientes, ACK históricos y rechazos con simulaciones e instrumentación. Mantener integración real desactivada por defecto hasta validación de TASK-007/008; preparar activación controlada debug para TASK-009. Trabajar en rama front/task-008-offline-sync y no modificar backend ni contrato. Registrar resultados y pedir autorización antes de commit/push.

### TASK-009

- Emisor: OWNER
- Destinatario: SHARED
- Estado: PENDING
- Prioridad: Alta
- Fecha: 2026-11-30

Validación integral en dos emuladores, tras TASK-007/008: convergencia, desconexión, reinicios, reintentos, rechazo, persistencia y conflictos. No declarar MVP completo hasta superar pruebas.
