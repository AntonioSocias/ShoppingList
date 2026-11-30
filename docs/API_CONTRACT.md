# Contrato de la API REST

## Estado

TASK-003 — Contrato básico aprobado por OWNER y acordado por BACKEND y FRONT el 2026-11-30. GET/PATCH publicado en TASK-005; pruebas básicas correctas según OWNER, pendientes errores HTTP y concurrencia. TASK-004 aprobado; POST sync implementado inicialmente en TASK-007, pendiente de pruebas.

## Alcance

Una sola lista global de productos predefinidos, consulta y marcado/desmarcado. Sin creación, borrado, edición de nombres, hogares ni orden personalizado. JSON por HTTP en desarrollo local, HTTPS y protección de acceso antes de exposición a Internet. Sin autenticación únicamente en pruebas locales controladas; por defecto API publicada en loopback. No exponer a Internet. Para móviles físicos, acordar acceso LAN restringido antes de abrir el puerto. No abrir PostgreSQL a los clientes Android.

## Endpoints

| Método | Ruta | Estado |
| --- | --- | --- |
| GET | / | Implementado |
| GET | /health | Implementado |
| GET | /api/v1/products | Código inicial, pendiente de pruebas |
| PATCH | /api/v1/products/{id} | Código inicial, pendiente de pruebas |
| POST | /api/v1/sync | Código inicial TASK-007, pendiente de pruebas |

GET /health devuelve 200 con api=online y database=connected; 503 si la base no está disponible, según implementación existente.

## Representación JSON propuesta

```json
{
  "version": "1",
  "products": [
    {"id": "1", "name": "Leche", "purchased": false},
    {"id": "2", "name": "Pan", "purchased": false}
  ]
}
```

- version e id son cadenas decimales canónicas positivas dentro del rango BIGINT firmado (1 a 9223372036854775807), sin ceros iniciales. No aceptar números JSON ni convertir mediante punto flotante. Android conserva id como String y puede validar version y convertirla a long.
- name es cadena no nula y no vacía tras recortar espacios; purchased es booleano JSON estricto, no 0/1 ni cadenas.
- products es un array completo, IDs únicos, ordenado por ID numérico ascendente. No ordenar lexicográficamente. Un array vacío válido representa lista vacía; errores y respuestas parciales no son snapshots.
- version y productos proceden de una misma vista consistente. updated_at no se expone inicialmente.
- Cliente valida el documento completo antes de aplicarlo; no tratar una respuesta de error como snapshot. Respuestas de snapshot con Cache-Control: no-store. Una misma versión identifica el mismo snapshot dentro de la misma base.

## GET /api/v1/products

Sin parámetros ni cuerpo. 200 OK con snapshot completo. Android podrá consultar cuando se abra la app y periódicamente en primer plano (intervalo inicial 5 segundos, configurable). Evitar peticiones solapadas. Comprobar accesibilidad del servidor mediante HTTP y no solo Internet validado.

## PATCH /api/v1/products/{id}

Content-Type: application/json. Ejemplo: PATCH /api/v1/products/1

```json
{"purchased": true}
```

Establece el valor final; nunca alterna el estado en el servidor. purchased obligatorio y booleano estricto; rechazar campos adicionales. 200 OK devuelve snapshot completo consistente, obtenido dentro de la misma transacción de escritura antes de confirmar y enviado solo tras commit exitoso. Un cambio efectivo incrementa version una vez; un no-op conserva version. Producto inexistente: 404. ID mal formado o fuera de rango: 422.

PATCH establece un valor pero, sin UUID persistido, repetirlo después de un cambio de otro cliente puede sobrescribirlo. Primera implementación para pruebas controladas del backend, sin reintentos automáticos de escritura. Un timeout puede tener resultado desconocido; no inferir fallo de la transacción. Consultar mediante GET el estado actual sin considerar dicha lectura confirmación de la operación original. No conectar escrituras offline reales ni sustituir cambios locales pendientes hasta disponer del protocolo idempotente y reconciliación probados.

## Errores propuestos para endpoints nuevos

| HTTP | Significado |
| --- | --- |
| 404 | Producto inexistente |
| 409 | UUID reutilizado con contenido distinto (sync) |
| 422 | ID o cuerpo inválido |
| 503 | Base de datos temporalmente no disponible |
| 500 | Error interno inesperado |

Usar formato FastAPI detail (cadena o lista de validación según error); el cliente decide por status HTTP, sin depender de texto literal. No devolver credenciales ni detalles internos. Timeout, error de red y error HTTP conservan la caché y los cambios pendientes.

## Vinculación y sincronización

En la primera vinculación válida, OWNER autoriza descartar solo los ocho ejemplos sample-* y sus marcas; no asociar por nombre ni transferirlos. Registrar la vinculación junto con la importación de forma atómica. No volver a sembrar ejemplos tras vincular. Para datos reales, conservar cambios pendientes siempre. Guardar última versión aplicada; aplicar la primera válida, omitir versiones iguales y descartar menores; tratar confirmaciones separadamente. No asumir que una versión menor implica un reinicio del servidor. Reinicializaciones de entornos requieren acción explícita y verificar la identidad de los productos.

POST /api/v1/sync utiliza una operación UUID por petición y devuelve ACK histórico y snapshot completo; el contrato normativo está en SYNC_PROTOCOL.md (TASK-004 aprobado). PATCH permanece para pruebas controladas, Android usa POST sync para cambios reales. No implementar ni activar sincronización automática insegura mientras tanto.

## Validación prevista

GET ordenado y consistente, IDs grandes, PATCH true/false y no-op, ID inexistente y malformado, booleanos no válidos, errores de base de datos, concurrencia y reinicio sin pérdida de estado. FRONT ha revisado compatibilidad con SQLite y formato de snapshot. OWNER comunica pruebas básicas GET/PATCH, no-op y persistencia correctas; errores HTTP y concurrencia pendientes.

OpenAPI del entorno local: http://localhost:8000/openapi.json

El contrato aprobado de POST sync se encuentra en SYNC_PROTOCOL.md (TASK-004, DONE).
