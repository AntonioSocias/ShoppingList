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
- [x] Crear modelos SQLAlchemy (validación local comunicada por OWNER).
- [x] Configurar Alembic y ejecutar primera migración (OWNER).
- [x] Cargar productos predefinidos de forma idempotente (OWNER).
- [x] Implementar consulta y marcado/desmarcado de productos (pruebas básicas OWNER).
- [ ] Implementar sincronizacion.
- [ ] Crear pruebas automatizadas.

## Fase 4 - Integracion Android

- [x] Definir contrato de la API (TASK-003, DONE).
- [x] Preparar cliente HTTP aislado y pruebas (TASK-006, DONE, integrado en main).
- [ ] Implementar cola de cambios pendientes.
- [ ] Adaptar importSnapshot.
- [ ] Probar sincronizacion.
- [ ] Probar funcionamiento offline.
- [ ] Probar conflictos entre dispositivos.

## Alcance y evolución

MVP: una única lista, dos usuarios/dispositivos, productos predefinidos, marcado/desmarcado, orden ascendente por ID y sincronización offline sin pérdida de cambios. Antes de importar snapshots automáticamente debe garantizarse la conservación de operaciones locales pendientes.

Fuera del alcance inicial: múltiples listas, hogares, miembros, invitaciones, CRUD completo y orden personalizado. Sin autenticación solo en pruebas locales controladas; API en loopback por defecto. Cualquier exposición a Internet requiere protección.

## Siguiente tarea

TASK-004 sigue en REVIEW. FRONT registró la revisión de SQLite, cola y reconciliación. Quedan el acuerdo con BACKEND y la validación de OWNER. [TASK-004](AGENT_HANDOFF.md#task-004) TASK-005 sigue IN_PROGRESS: OWNER comunica pruebas básicas correctas; pendientes errores HTTP y concurrencia. TASK-006 DONE, cliente aislado integrado; no se han ejecutado peticiones reales desde Android. Tras acuerdo del protocolo, formalizar implementación de POST sync y cola SQLite en paralelo, y pruebas de integración de dos emuladores.
