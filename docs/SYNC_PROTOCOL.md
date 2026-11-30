# Protocolo de sincronización

## Estado

TASK-004: protocolo acordado por BACKEND y FRONT y aprobado por OWNER; DONE. Implementación TASK-007/008 pendiente de validación. No activa todavía la sincronización automática ni modifica el contrato GET/PATCH aprobado. Una lista, productos predefinidos, marcado/desmarcado y dos dispositivos inicialmente.

## Principios

SQLite es la fuente visible local. PostgreSQL es la autoridad del estado compartido. Guardar cada cambio real y su operación pendiente en una sola transacción SQLite. Enviar el valor final de purchased, nunca toggle. Una operación nueva tiene UUID generado por el cliente; los reintentos conservan UUID y contenido. Enviar en orden de secuencia local, una operación en vuelo por dispositivo. No usar hora de dispositivos para resolver conflictos.

## Transporte acordado para POST /api/v1/sync

Una operación por petición inicialmente: es suficiente para dos dispositivos, evita semántica de lotes parciales y permite ampliar después.

Solicitud:
```json
{"operation_id":"a84b3e29-1e62-4f9b-95fa-c657192cb204","product_id":"1","purchased":true}
```

Respuesta 200:
```json
{
  "ack":{"operation_id":"a84b3e29-1e62-4f9b-95fa-c657192cb204","applied_version":"4"},
  "snapshot":{"version":"4","products":[{"id":"1","name":"Leche","purchased":true}]}
}
```

Ejemplo abreviado del catálogo; en ejecución siempre se devuelve snapshot completo. UUID canónico en cadena minúscula con guiones, product_id y versiones con las reglas BIGINT de TASK-003, booleano estricto y sin campos adicionales en solicitud. ACK identifica la operación aceptada, no promete que su estado siga vigente si otro dispositivo lo modificó. Un reintento válido devuelve el ACK histórico y snapshot actual consistente. applied_version <= snapshot.version. Un no-op nuevo también se registra, con versión vigente. El servidor rechaza UUID reutilizado con contenido distinto (409), producto inexistente (404), solicitud inválida (422); 503/500/transporte pueden dejar resultado incierto y permiten reintento del mismo UUID.

## Servidor

Segunda migración: processed_operations según DATABASE.md. UUID PK, product_id BIGINT, purchased BOOLEAN, applied_version BIGINT positivo, processed_at TIMESTAMPTZ, todos NOT NULL. No borrar registros de deduplicación durante MVP; política de retención futura. Sin FK inicialmente para permitir conservar confirmaciones históricas tras futuros borrados.

En una transacción: bloquear list_state, consultar UUID; si ya existe y coincide el contenido, devolver ACK histórico y snapshot actual sin aplicar de nuevo. Si existe y difiere, 409 sin mutar. Si es nuevo, validar producto, actualizar estado si cambia, incrementar versión solo ante cambio efectivo, insertar registro de operación y obtener snapshot consistente. Enviar respuesta únicamente después de commit. Todas las escrituras PATCH y sync comparten orden de bloqueo. Última operación nueva aceptada por el servidor gana, incluso si se creó antes offline; duplicados no alteran este orden. Política aprobada por OWNER.

## Android

Migración incremental desde SQLite v1, sin borrado destructivo. Conservar shopping_items y position; añadir metadatos de vinculación y última versión aplicada (long nullable inicialmente), y cola con secuencia local creciente INTEGER PRIMARY KEY AUTOINCREMENT, UUID único, product_id TEXT, purchased, estado y motivo de rechazo. No persistir applied_version ni estado en vuelo/confirmado en el MVP porque ACK y snapshot llegan juntos. Sin borrado en cascada.

Primera vinculación válida: aplicar catálogo remoto completo, registrar versión y vinculación de forma atómica, descartar exclusivamente ejemplos sample-* y sus marcas según DEC-013. No reasignarlos ni transmitirlos. No volver a sembrarlos tras vincular. Si falla, conservar datos locales. Si existen filas no pertenecientes a los ocho ejemplos antes de vincular, detener la vinculación y conservarlas.

Cada toque posterior calcula el valor final desde la vista local y encola la operación en una transacción. shopping_items conserva exclusivamente la base remota; la vista proyecta la última operación pendiente por producto y secuencia, sin segunda tabla de productos. La interfaz muestra el resultado inmediato. El sincronizador procesa pendientes en orden, sin solapamientos, con reintentos limitados por backoff y sin bucles rápidos; conserva operaciones ante cierre o falta de red. Al volver a primer plano o reconectar, reanuda. Consulta GET en primer plano cada 5 segundos configurable cuando no haya petición en vuelo; no usar PATCH para escrituras reales con reintentos.

Validar snapshot y ACK completos antes de modificar SQLite. En una transacción: comparar versión con última aplicada, sustituir base local solo para snapshot nuevo, retirar únicamente el UUID confirmado si la versión local alcanza applied_version; recalcular la proyección con las restantes en orden. Para versión igual o antigua no sustituir, pero procesar ACK válido y reconciliar sobre la base local. La base remota en shopping_items y la proyección calculada permiten reconciliar incluso con versión igual; no persistir ACK separado porque el sobre completo asegura cobertura de applied_version. Un ACK no se acepta si UUID no coincide con la operación enviada o applied_version supera la versión del snapshot de respuesta. Errores de red/JSON conservan caché y cola.

Rechazo definitivo (404/409/422): conservar operación y motivo, mostrar aviso, no reintentar indefinidamente ni reasignar producto; pausar la cola hasta resolución explícita, sin perder cambios posteriores. Excluir la operación rechazada de la proyección y conservar visibles las posteriores pendientes. Si falta un producto con pendientes, conservarlas y señalar la discrepancia. No confundir GET con confirmación. No activar sincronización hasta probar reconciliación y deduplicación.

## Reinicios y alcance

Reiniciar contenedor conservando volumen mantiene IDs, versión y ACK. Una base distinta puede reutilizar IDs y versiones; no tratar una versión baja como reinicio seguro. Para MVP, reinicialización de entorno de pruebas requiere acción explícita y revisión de pendientes antes de reenviar; no restaurar/recrear base mientras dispositivos vinculados puedan sincronizar automáticamente. Identificador persistente de instancia de servidor se evaluará si se necesita detectar restauraciones automáticamente.

HTTP sin autenticación solo en entorno controlado, API loopback por defecto. Emulador 10.0.2.2. No abrir acceso LAN o Internet sin decisión y protección correspondiente.

## Aceptación

Dos dispositivos: marcar/desmarcar, convergencia, desconexión y reinicio Android, reintento después de commit sin respuesta, UUID duplicado con cambio intermedio del otro dispositivo, UUID reutilizado con contenido distinto, no-op, orden local, snapshot antiguo/igual/vacío, errores inválidos y rechazo definitivo. Probar migración v1, primera vinculación, persistencia tras reinicio y concurrencia. Pruebas de implementación pendientes. No activar sincronización real antes de superar pruebas de reconciliación y deduplicación.
