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
- Estado: REVIEW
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

La revisión de BACKEND está pendiente. TASK-002 sigue en `REVIEW`.
