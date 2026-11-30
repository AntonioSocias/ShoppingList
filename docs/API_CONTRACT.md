# Contrato de la API REST

## Estado

TASK-003 — Propuesta BACKEND del 2026-11-30 en REVIEW. Pendiente de acuerdo de FRONT y validación de OWNER. No es un contrato definitivo ni implica endpoints implementados. El esquema de TASK-002 está validado.

## Alcance

Una sola lista global de productos predefinidos, consulta y marcado/desmarcado. Sin creación, borrado, edición de nombres, hogares ni orden personalizado. JSON por HTTP en desarrollo local, HTTPS y protección de acceso antes de exposición a Internet. La estrategia de autenticación local sigue pendiente de acuerdo. No abrir PostgreSQL a los clientes Android.

## Endpoints

| Método | Ruta | Estado |
| --- | --- | --- |
| GET | / | Implementado |
| GET | /health | Implementado |
| GET | /api/v1/products | Propuesto |
| PATCH | /api/v1/products/{id} | Propuesto |
| POST | /api/v1/sync | Reservado para fase offline; sin contrato definitivo |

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
- Cliente valida el documento completo antes de aplicarlo; no tratar una respuesta de error como snapshot. No cachear respuestas de lista en intermediarios (Cache-Control: no-store propuesto).

## GET /api/v1/products

Sin parámetros ni cuerpo. 200 OK con snapshot completo. Android podrá consultar cuando se abra la app y periódicamente en primer plano (intervalo inicial candidato 5 segundos, no definitivo). Evitar peticiones solapadas. Comprobar accesibilidad del servidor mediante HTTP y no solo Internet validado.

## PATCH /api/v1/products/{id}

Content-Type: application/json. Ejemplo: PATCH /api/v1/products/1

```json
{"purchased": true}
```

Establece el valor final; nunca alterna el estado en el servidor. purchased obligatorio y booleano estricto; rechazar campos adicionales. 200 OK devuelve snapshot completo consistente, obtenido dentro de la misma transacción de escritura antes de confirmar y enviado solo tras commit exitoso. Un cambio efectivo incrementa version una vez; un no-op conserva version. Producto inexistente: 404. ID mal formado o fuera de rango: 422.

PATCH establece un valor pero, sin UUID persistido, repetirlo después de un cambio de otro cliente puede sobrescribirlo. Primera implementación para pruebas controladas del backend, sin reintentos automáticos de escritura. Un timeout puede tener resultado desconocido; no inferir fallo de la transacción. No conectar escrituras offline reales ni sustituir cambios locales pendientes hasta disponer del protocolo idempotente y reconciliación probados.

## Errores propuestos para endpoints nuevos

| HTTP | Significado |
| --- | --- |
| 404 | Producto inexistente |
| 422 | ID o cuerpo inválido |
| 503 | Base de datos temporalmente no disponible |
| 500 | Error interno inesperado |

Usar formato FastAPI detail (cadena o lista de validación según error); el cliente decide por status HTTP, sin depender de texto literal. No devolver credenciales ni detalles internos. Timeout, error de red y error HTTP conservan la caché y los cambios pendientes.

## Vinculación y sincronización

En la primera vinculación válida, OWNER autoriza descartar solo los ocho ejemplos sample-* y sus marcas; no asociar por nombre ni transferirlos. Registrar la vinculación junto con la importación de forma atómica. No volver a sembrar ejemplos tras vincular. Para datos reales, conservar cambios pendientes siempre. Guardar última versión aplicada; rechazar snapshots antiguos y tratar confirmaciones separadamente. No asumir que una versión menor implica un reinicio del servidor. Reinicializaciones de entornos requieren acción explícita y verificar la identidad de los productos.

POST /api/v1/sync queda reservado para operaciones UUID, confirmaciones y snapshots. Formato, orden, deduplicación, versiones aplicadas, conflictos, rechazos y retención se acuerdan en el protocolo siguiente. No implementar ni activar sincronización automática insegura mientras tanto.

## Validación prevista

GET ordenado y consistente, IDs grandes, PATCH true/false y no-op, ID inexistente y malformado, booleanos no válidos, errores de base de datos, concurrencia y reinicio sin pérdida de estado. FRONT revisará compatibilidad con SQLite y el formato de snapshot. No se han ejecutado pruebas de estos endpoints todavía.

OpenAPI del entorno local: http://localhost:8000/openapi.json
