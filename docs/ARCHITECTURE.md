# Arquitectura de ShoppingList

## Android

- Java.
- SQLite.
- Android Studio.
- Arquitectura offline-first.

## Backend

- Python 3.12.
- FastAPI.
- PostgreSQL 17.
- SQLAlchemy.
- Alembic.
- Docker Compose.

## Comunicacion

- API REST.
- Formato JSON.
- HTTP durante desarrollo local.
- HTTPS obligatorio en produccion.

## Principios

SQLite almacena el estado local de la aplicacion.
PostgreSQL almacena el estado de la única lista compartida del MVP.

La aplicacion debe poder funcionar sin conexion.

## Entorno de desarrollo

- API: puerto 8000.
- PostgreSQL: puerto 5432.
- Swagger: http://localhost:8000/docs
- Health: http://localhost:8000/health

## Arquitectura del servidor

Propuesta: monolito modular.

## Alcance inicial aprobado por OWNER (2026-11-30)

- Una única lista compartida por dos usuarios/dispositivos inicialmente.
- Productos predefinidos en PostgreSQL; Android permite marcar y desmarcar.
- Orden ascendente por ID del servidor; no implementar orden personalizado todavía.
- Mantener SQLite y funcionamiento offline sin perder cambios locales pendientes.
- CRUD desde Android, orden personalizado, múltiples listas y gestión de hogares/miembros quedan fuera del alcance inicial.
- El diseño de la base de datos se concreta en TASK-002. El contrato API y el protocolo de sincronización siguen pendientes de validación conjunta.
- Autenticación y mecanismo de actualización periódica pendientes de decisión; HTTPS y protección de acceso antes de exponer el servidor a Internet.
