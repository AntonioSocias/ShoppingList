# Registro de decisiones tecnicas

## Confirmadas

- Android desarrollado en Java.
- SQLite como almacenamiento local.
- Python para el backend.
- PostgreSQL como base de datos remota.
- Docker Compose para desarrollo local.

## Implementadas en el entorno inicial

- FastAPI.
- SQLAlchemy.
- Python 3.12.
- PostgreSQL 17.
- Endpoints de comprobacion.
- Conexion entre API y PostgreSQL.

## Propuestas pendientes de validacion

- API REST versionada.
- Autenticacion JWT.
- Migraciones Alembic.
- Sincronizacion mediante operaciones y snapshots.
- Idempotencia mediante identificadores de operacion.
- Resolucion de conflictos mediante orden del servidor.
- WorkManager para sincronizacion Android.

## Nuevas decisiones

Registrar fecha, decision, motivo y componentes afectados.

### 2026-11-25 — Identidad de los agentes (aprobada por OWNER)

- BACKEND: agente responsable del servidor Python y arquitectura general.
- FRONT: agente responsable de Android.
- OWNER: propietario y responsable de validar decisiones.
- SHARED: tareas o decisiones conjuntas.
- Motivo: simplificar referencias y mantener identidades independientes de la herramienta utilizada.
- Componentes afectados: coordinación y documentación compartida; sin cambios funcionales.

### 2026-11-30 — Alcance inicial del MVP (aprobado por OWNER)

- DEC-001: una única lista global compartida.
- DEC-002: dos usuarios/dispositivos inicialmente.
- DEC-003: catálogo de productos predefinido en PostgreSQL.
- DEC-004: Android permite marcar y desmarcar productos y compartir el estado.
- DEC-005: alta, edición y eliminación de productos desde Android se aplazan a una fase CRUD posterior.
- DEC-006: orden ascendente por ID del registro de PostgreSQL; sin campo de orden personalizado en el servidor por ahora.
- DEC-007: orden personalizado en una fase futura, conservando IDs estables.
- DEC-008: mantener funcionamiento offline y evitar pérdida de cambios locales.
- Motivo: validar la comunicación y persistencia de extremo a extremo antes de ampliar funcionalidades.
- Componentes afectados: BACKEND, FRONT y documentación compartida.
- Las entidades de hogares, miembros y múltiples listas quedan fuera del MVP. Autenticación, polling y contrato API siguen pendientes de validación; el diseño de TASK-002 se registra más abajo; no exponer el servidor sin protección a Internet.

### 2026-11-30 — Diseño de TASK-002 (aprobado por OWNER y revisado por FRONT)

- DEC-009: products con BIGINT IDENTITY, name, purchased y updated_at; sin revisión individual ni position en servidor. IDs serializados como cadenas; position local conserva el orden del snapshot.
- DEC-010: list_state con una sola fila y versión global, incrementada únicamente con cambios efectivos, en la misma transacción.
- DEC-011: diez productos iniciales mediante migración de datos Alembic registrada una sola vez.
- DEC-012: primera implementación limitada a products y list_state; processed_operations se diseña ahora pero se migra en la fase offline.
- Motivo: simplicidad del MVP y compatibilidad con Android. Detalles y restricciones en DATABASE.md.
- Bloqueos de escritura, estrategia de snapshot consistente y contrato de idempotencia se concretarán en la implementación y el protocolo conjunto. El tratamiento de ejemplos se resuelve más abajo. No habilitar sincronización que pierda cambios locales.
- No se ha implementado código ni ejecutado migraciones.

### 2026-11-30 — Cierre de TASK-002

- DEC-013 (aprobada por OWNER): descartar los ocho productos de demostración y sus marcas locales únicamente durante la primera vinculación válida al catálogo remoto. Sin migración asistida ni asociación por nombre. No afecta a datos reales posteriores ni autoriza reinicializaciones automáticas.
- FRONT confirma compatibilidad del esquema. BACKEND acepta IDs como cadenas, orden numérico recibido, metadatos de versión y migraciones SQLite conservadoras. Se acepta version como cadena decimal en la propuesta de contrato; el contrato completo sigue sujeto a validación conjunta.
- TASK-002 cerrada como diseño; no se han ejecutado migraciones ni pruebas nuevas.

### 2026-11-30 — Cierre de TASK-003 (OWNER autoriza continuar)

- DEC-014: GET y PATCH devuelven snapshot completo, IDs y versión como cadenas; PATCH establece booleano estricto, sin toggle ni reintento automático.
- DEC-015: polling inicial de 5 segundos configurable, en primer plano, sin peticiones solapadas.
- DEC-016: HTTP sin autenticación solo para pruebas controladas; loopback por defecto, sin exposición a Internet. Acceso LAN físico requiere protección y autorización.
- FRONT y BACKEND conformes. Protocolo offline pendiente de TASK-004. No se autoriza pérdida de cambios reales.

### 2026-11-30 — Cierre TASK-004 (OWNER autoriza)

- DEC-017: POST sync de una operación UUID, ACK histórico y snapshot completo; deduplicación transaccional y retención de historial durante MVP.
- DEC-018: última operación nueva aceptada gana; duplicados y no-op no incrementan versión.
- DEC-019: SQLite v2 conserva base remota y proyecta pendientes en orden; ACK y snapshot se aplican en una transacción, sin estado confirmado persistente.
- DEC-020: rechazo definitivo conserva operación y pausa cola; excluir rechazada de la proyección. Reinicio de entorno requiere intervención explícita.
- Implementación y pruebas TASK-007/008 pendientes de validación; no activar integración real hasta superar pruebas.
