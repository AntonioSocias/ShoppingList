# Diseño de la base de datos

## Estado

Diseño preliminar pendiente de TASK-002, revisión de FRONT y validación de OWNER.

## Motor y gestión del esquema

PostgreSQL 17. SQLAlchemy y migraciones Alembic previstos.

## Alcance confirmado

Una única lista global, dos usuarios/dispositivos inicialmente, productos predefinidos y marcado/desmarcado. Orden ascendente por ID del registro. Sin múltiples listas, hogares, miembros ni campo de orden personalizado en el MVP. CRUD completo y orden personalizado se aplazan.

## Modelo preliminar (propuesta)

### products

| Campo | Tipo candidato |
| --- | --- |
| id | BIGINT generado por identidad, clave primaria |
| name | TEXT |
| purchased | BOOLEAN |
| revision | BIGINT |
| updated_at | TIMESTAMPTZ |

Evaluar restricciones, valores iniciales y necesidad de revision y updated_at. Propuesta: devolver el ID como cadena opaca en la API para compatibilidad con ShoppingItem de Android. Consultar por ORDER BY id ASC; SQLite puede conservar position como orden de snapshot.

### list_state

Tabla candidata de control global, con un único registro: id INTEGER, version BIGINT, updated_at TIMESTAMPTZ. Evaluar si es necesaria y cómo actualizarla atómicamente.

### processed_operations

Tabla candidata para idempotencia del servidor: operation_id UUID, processed_at TIMESTAMPTZ. Definir los datos necesarios para validar reintentos y devolver confirmaciones coherentes. La cola de operaciones pendientes vive en SQLite; no sustituirla por esta tabla.

## Pendiente de TASK-002

- Tipos definitivos, claves, restricciones, índices y valores por defecto.
- Generación de IDs estables y compatibilidad con los IDs de ejemplo de Android.
- Inicialización idempotente que no duplique productos ni restablezca estados de compra.
- Transacciones, revisión de lista y coherencia de snapshots.
- Requisitos de idempotencia, conservación de cambios locales y migraciones futuras.
- Validación conjunta de los aspectos de integración antes de implementar.

No crear tablas manualmente sin registrar la correspondiente migración.
