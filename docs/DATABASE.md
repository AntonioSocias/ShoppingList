# Diseño de la base de datos

## Estado

TASK-002: diseño aprobado por OWNER y revisión de compatibilidad de FRONT aceptada por BACKEND el 2026-11-30. Sin cambios en las tablas propuestas. Contrato API y protocolo de sincronización aún pendientes de acuerdo conjunto; sin implementación ni migraciones ejecutadas.

## Alcance

PostgreSQL 17, SQLAlchemy y Alembic. Una sola lista global, dos dispositivos inicialmente, productos predefinidos, marcado/desmarcado y orden numérico ascendente por ID. CRUD completo, orden personalizado, hogares, miembros y múltiples listas aplazados. Mantener funcionamiento offline sin pérdida de cambios.

## Primera migración: products y list_state

SQL de referencia para Alembic (no ejecutar manualmente):

```sql
CREATE TABLE products (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name TEXT NOT NULL CHECK (btrim(name) <> ''),
    purchased BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE list_state (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    version BIGINT NOT NULL DEFAULT 1 CHECK (version >= 1),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
```

No hay revisión individual ni campo position en PostgreSQL. Se permiten nombres repetidos. Los IDs son estables y no se reutilizan deliberadamente. Los índices de las claves primarias bastan para el MVP; no se prevén otros índices inicialmente. No hay claves foráneas entre las dos tablas. La migración debe insertar el único registro list_state (id=1, version=1); las operaciones normales no lo eliminan.

### Carga inicial

En una migración de datos versionada por Alembic, insertar una sola vez, en este orden: Leche, Pan, Huevos, Arroz, Pasta, Tomates, Patatas, Pollo, Manzanas, Agua, con purchased=false e IDs generados por PostgreSQL. La migración y su registro se ejecutan transaccionalmente; no ejecutar la carga en cada arranque ni usar el nombre como clave única. Repetir upgrade head sobre la misma base migrada no debe insertar duplicados ni cambiar marcas. No depender de IDs consecutivos sin huecos.

### Actualizaciones y coherencia

Cada cambio efectivo de purchased y el incremento de version se guardan en una única transacción; actualizar ambos updated_at explícitamente. Una petición que solicita el estado ya existente no incrementa version. Como propuesta de implementación, bloquear la fila list_state antes de leer/modificar productos (orden de bloqueo uniforme), serializando escrituras. Incrementar version mediante SQL, no mediante un valor leído fuera de la transacción. Para snapshots, leer versión y productos en una misma vista consistente (por ejemplo una transacción REPEATABLE READ de solo lectura o una única consulta). Leer productos con ORDER BY id ASC. No comparar timestamps de dispositivos para resolver conflictos. La política de última operación nueva aceptada sigue pendiente de acuerdo conjunto.

## Segunda migración: processed_operations (TASK-007)

| Campo | Tipo candidato |
| --- | --- |
| operation_id | UUID PRIMARY KEY |
| product_id | BIGINT NOT NULL |
| purchased | BOOLEAN NOT NULL |
| applied_version | BIGINT NOT NULL |
| processed_at | TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP |

Guardar el identificador y contenido de la operación, junto con la versión resultante, atómicamente con su aplicación. Un reintento con el mismo ID y contenido devuelve confirmación sin repetir el cambio ni incrementar versión; reutilizar ID con contenido distinto se rechaza. La confirmación histórica no sustituye al snapshot actual. TASK-004 acuerda ACK histórico, 409 por contenido distinto, retención completa durante MVP y ausencia de FK para preservar historial. product_id y applied_version positivos. Segunda migración publicada, pendiente de ejecución. La clave primaria es el índice inicial. No crear esta tabla en la primera migración. No habilitar reintentos offline de escrituras ni importación automática que pueda perder cambios antes de implementar y probar la idempotencia y reconciliación correspondientes.

## Compatibilidad Android y API (propuesta para revisión conjunta)

- Serializar id BIGINT como cadena decimal opaca; Android ShoppingItem y SQLite ya usan String/TEXT.
- La lista se devuelve ordenada numéricamente por ID; Android conserva su campo position local derivado del orden recibido, sin ordenar cadenas lexicográficamente.
- Snapshot completo candidato: {"version":"1","products":[{"id":"1","name":"Leche","purchased":false}]}.
- updated_at no necesita exponerse inicialmente. Se acepta para el contrato candidato version como cadena decimal positiva de 64 bits, al igual que los IDs; Android puede validarla y convertirla a long sin pérdida de precisión. La versión global permite descartar snapshots antiguos. Los detalles de protocolo siguen pendientes.
- OWNER autoriza descartar exclusivamente los ocho productos de demostración sample-0 a sample-7 y sus marcas durante la primera vinculación válida con el servidor. No se trasladan ni reasignan por nombre; no se requiere interfaz de migración de ejemplos. La sustitución y el registro de vinculación deben ser atómicos, tras validar el snapshot completo; si falla, conservar la lista local. Esta excepción no autoriza borrar cambios reales posteriores.
- Mantener cola duradera en SQLite, registrar cambios y operaciones en una misma transacción local y reaplicar pendientes al importar. No eliminar operaciones hasta confirmación. Acordar migración SQLite, inicialización, orden, reintentos y tratamiento de errores con FRONT antes de activar sincronización.

## Pruebas de aceptación previstas

Migración en base vacía; repetir upgrade y reiniciar Docker sin duplicar ni restablecer compras; IDs únicos y orden numérico; restricciones de nombres y estados; actualización efectiva incrementa una vez la versión, no-op no la incrementa; rollback y concurrencia sin versiones incoherentes; snapshot consistente. En la segunda fase, reintentos duplicados, reutilización de ID con contenido diferente, desconexiones y conservación de operaciones locales.

Diseño documental únicamente. No crear tablas manualmente sin migración registrada. No se han ejecutado pruebas SQL ni Android en TASK-002.
