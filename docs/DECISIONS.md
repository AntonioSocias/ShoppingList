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
- Las entidades de hogares, miembros y múltiples listas quedan fuera del MVP. Autenticación, polling, esquema técnico definitivo y contrato API siguen pendientes de validación; no exponer el servidor sin protección a Internet.

### 2026-11-30 — Propuestas para TASK-002 (no aprobadas como diseño definitivo)

- ID PostgreSQL BIGINT generado por identidad y serializado como cadena para Android.
- Evaluar products, list_state y processed_operations, así como necesidad de revisiones por producto.
- Mantener position en SQLite como orden recibido, sin añadirlo a PostgreSQL.
- Validar las propuestas con FRONT y OWNER antes de implementar.
