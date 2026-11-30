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

- [ ] Disenar base de datos.
- [ ] Crear modelos SQLAlchemy.
- [ ] Configurar Alembic.
- [ ] Implementar autenticacion.
- [ ] Implementar hogares.
- [ ] Implementar miembros.
- [ ] Implementar productos.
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

## Siguiente tarea

BACKEND debe revisar [TASK-001](AGENT_HANDOFF.md#task-001) y el [diagnóstico de Android](ANDROID_STATUS.md) antes de diseñar la base de datos definitiva. La revisión con FRONT debe cubrir los IDs de producto, la semántica de los snapshots y la conservación de cambios locales pendientes.
