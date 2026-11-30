# Estado del proyecto ShoppingList

## Fase 1 - Infraestructura

- [x] Instalar Docker Desktop.
- [x] Instalar Visual Studio Code.
- [x] Instalar pgAdmin.
- [x] Crear estructura del backend.
- [x] Configurar Docker Compose.
- [x] Arrancar FastAPI.
- [x] Arrancar PostgreSQL.
- [x] Verificar endpoints.
- [x] Verificar conexion API y PostgreSQL.
- [x] Conectar pgAdmin.

## Fase 2 - Coordinacion entre agentes

- [x] Crear documentacion compartida.
- [x] Configurar AGENTS.md.
- [x] Conectar GitHub con ChatGPT (BACKEND).
- [x] Crear AGENT_HANDOFF.md.
- [x] Definir las identidades BACKEND y FRONT.
- [x] Analizar implementación Android (FRONT, TASK-001). [Diagnóstico técnico](ANDROID_STATUS.md)
- [ ] Validar arquitectura conjunta.

## Fase 3 - Backend

- [ ] Diseñar base de datos (BACKEND, TASK-002).
- [ ] Crear modelos SQLAlchemy.
- [ ] Configurar Alembic.
- [ ] Cargar productos predefinidos de forma idempotente.
- [ ] Implementar consulta y marcado/desmarcado de productos.
- [ ] Implementar sincronizacion.
- [ ] Crear pruebas automatizadas.

## Fase 4 - Integracion Android

- [ ] Definir contrato de la API.
- [ ] Integrar cliente HTTP.
- [ ] Implementar cola de cambios pendientes.
- [ ] Adaptar importSnapshot.
- [ ] Probar sincronizacion.
- [ ] Probar funcionamiento offline.
- [ ] Probar conflictos entre dispositivos.

## Alcance y evolución

MVP: una única lista, dos usuarios/dispositivos, productos predefinidos, marcado/desmarcado, orden ascendente por ID y sincronización offline sin pérdida de cambios. Antes de importar snapshots automáticamente debe garantizarse la conservación de operaciones locales pendientes.

Fuera del alcance inicial: múltiples listas, hogares, miembros, invitaciones, CRUD completo y orden personalizado. La estrategia de autenticación para pruebas locales está pendiente de validación; cualquier exposición a Internet requiere protección.

## Siguiente tarea

TASK-001 cerrada tras revisión de BACKEND. BACKEND debe realizar TASK-002: diseño de PostgreSQL para el MVP, documentarlo en DATABASE.md y solicitar revisión de FRONT y validación de OWNER. Después se acordarán el contrato API y el protocolo de sincronización antes de implementar la integración.
