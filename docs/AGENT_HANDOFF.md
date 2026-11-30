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
- Estado: REVIEW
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

Pendiente.

