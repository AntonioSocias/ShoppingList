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

- [x] Diseñar base de datos (BACKEND, TASK-002): aprobado por OWNER y revisado por FRONT.
- [ ] Crear modelos SQLAlchemy (código inicial publicado, pendiente de pruebas).
- [ ] Configurar Alembic (código inicial publicado, pendiente de ejecución).
- [ ] Cargar productos predefinidos de forma idempotente.
- [ ] Implementar consulta y marcado/desmarcado de productos.
- [ ] Implementar sincronizacion.
- [ ] Crear pruebas automatizadas.

## Fase 4 - Integracion Android

- [x] Definir contrato de la API (TASK-003, DONE).
- [x] Preparar cliente HTTP aislado y pruebas (FRONT, TASK-006 en REVIEW). [TASK-006](AGENT_HANDOFF.md#task-006)
- [ ] Implementar cola de cambios pendientes.
- [ ] Adaptar importSnapshot.
- [ ] Probar sincronizacion.
- [ ] Probar funcionamiento offline.
- [ ] Probar conflictos entre dispositivos.

## Alcance y evolución

MVP: una única lista, dos usuarios/dispositivos, productos predefinidos, marcado/desmarcado, orden ascendente por ID y sincronización offline sin pérdida de cambios. Antes de importar snapshots automáticamente debe garantizarse la conservación de operaciones locales pendientes.

Fuera del alcance inicial: múltiples listas, hogares, miembros, invitaciones, CRUD completo y orden personalizado. Sin autenticación solo en pruebas locales controladas; API en loopback por defecto. Cualquier exposición a Internet requiere protección.

## Siguiente tarea

TASK-005 BACKEND: ejecutar y comprobar migración y endpoints del código inicial. TASK-006 FRONT: cliente HTTP aislado y pruebas simuladas completados, pendientes de revisión. TASK-004 SHARED: definir protocolo offline. TASK-003 DONE. Ninguna migración ni prueba de ejecución realizada por BACKEND todavía.
