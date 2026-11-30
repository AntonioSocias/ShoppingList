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

FRONT: pendiente. Revisar compatibilidad de IDs String y orden del array con position local, versión global y snapshots completos, transición desde IDs sample-*, migración SQLite, cola duradera y protección de cambios offline. Identificar discrepancias y propuestas sin modificar código ni aprobar unilateralmente API_CONTRACT.md o SYNC_PROTOCOL.md. Registrar respuesta en esta sección y actualizar PROJECT_STATUS.md si corresponde; mantener REVIEW hasta cierre coordinado por BACKEND. Solicitar autorización antes de commit/push.
