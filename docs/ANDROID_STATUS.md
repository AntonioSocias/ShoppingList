# Estado técnico de Android

Auditoría de FRONT para TASK-001, dirigida a BACKEND antes del diseño de PostgreSQL. El alcance es la aplicación Android existente.

## Proyecto y arquitectura

- Módulo Gradle `:app`, código Java 11, interfaz con vistas XML, View Binding, Material y Jetpack Navigation. Usa el paquete `com.example.shoppinglist`, con `minSdk 24` y `compileSdk` y `targetSdk` 37.
- [MainActivity](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/MainActivity.java) configura la barra, los márgenes del sistema y el controlador de navegación. El [grafo](../ShoppingList-Android/app/src/main/res/navigation/nav_graph.xml) arranca en [FirstFragment](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/FirstFragment.java), que muestra la lista, tacha los artículos comprados y permite alternar su estado al tocar una fila. También expone «Comprado» o «Pendiente» a los servicios de accesibilidad. `SecondFragment` contiene navegación de plantilla. La opción de ajustes carece de pantalla y el botón para añadir productos está deshabilitado en [activity_main.xml](../ShoppingList-Android/app/src/main/res/layout/activity_main.xml).
- [ShoppingListViewModel](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/ShoppingListViewModel.java) se crea con alcance de `FirstFragment` y expone la lista guardada, el aviso de lista desactualizada y los errores de almacenamiento mediante `LiveData`. Ejecuta las lecturas y escrituras en un ejecutor de un solo hilo por instancia. El fragmento observa los datos según el ciclo de vida de su vista.
- [ShoppingListDatabase](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/ShoppingListDatabase.java) encapsula el acceso directo a SQLite con `SQLiteOpenHelper`. La pantalla obtiene los datos de SQLite incluso cuando hay conexión.

## Modelo y esquema local

[ShoppingItem](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/ShoppingItem.java) es inmutable. Tiene `id` y `name` de tipo `String` no nulo y `purchased` de tipo `boolean`. El nombre puede repetirse. La identidad de una fila y la alternancia de su estado dependen de `id`. El modelo no valida un formato de ID concreto.

`shopping_list.db` usa el esquema versión 1 y contiene la tabla `shopping_items`:

| Columna | Definición |
| --- | --- |
| `id` | `TEXT NOT NULL PRIMARY KEY` |
| `name` | `TEXT NOT NULL` |
| `purchased` | `INTEGER NOT NULL CHECK (purchased IN (0, 1))` |
| `position` | `INTEGER NOT NULL`, orden local de presentación |

La aplicación consulta las filas por `position`. Al crear la base, carga ocho ejemplos de recursos con IDs `sample-0` a `sample-7` y `purchased = false`. El esquema actual representa una sola lista y carece de hogares, usuarios, revisiones, marcas de borrado y operaciones pendientes. Una actualización de versión requiere una migración explícita porque `onUpgrade` lanza una excepción.

## Importación del snapshot

1. `importSnapshot(List<ShoppingItem>)` recibe en el hilo principal una lista completa ya convertida a objetos. Hace una copia y rechaza elementos nulos antes de encolar el trabajo.
2. `replaceItems` borra las filas e inserta el snapshot en una transacción. Conserva los IDs, nombres y estados recibidos, y recalcula las posiciones a partir del orden de la lista.
3. Un snapshot vacío deja la lista vacía. Si una inserción falla, por ejemplo por IDs duplicados, SQLite revierte la transacción y conserva la lista anterior. El ViewModel publica el error de almacenamiento.
4. Tras guardar correctamente, el ViewModel borra la bandera de fallo de sincronización y vuelve a leer SQLite para publicar la lista. El aviso puede seguir visible si falta Internet validado.

La sustitución completa prevalece sobre las modificaciones locales ejecutadas antes de importar. La transacción protege la integridad del reemplazo, pero un snapshot válido con un `purchased` anterior puede sobrescribir un cambio local. Un producto ausente del snapshot desaparece de SQLite.

## Funcionamiento sin conexión y acceso al servidor

- Tocar un producto actualiza `purchased = 1 - purchased` por ID en SQLite y relee la lista. El valor persiste al reabrir la base. El cambio local no depende de la conectividad. Actualmente solo se persiste el valor resultante, sin historial ni cola para enviarlo.
- El ViewModel observa la red predeterminada mediante `ConnectivityManager`. Considera Internet disponible cuando la red anuncia tanto `NET_CAPABILITY_INTERNET` como `NET_CAPABILITY_VALIDATED`. Cuando falta Internet validado o se registra un fallo de sincronización, el fragmento mantiene los datos guardados visibles y muestra un aviso. Los errores de SQLite tienen un mensaje propio.
- El [manifest](../ShoppingList-Android/app/src/main/AndroidManifest.xml) declara `ACCESS_NETWORK_STATE` y carece de permiso `INTERNET`. El código de la aplicación no contiene cliente HTTP, URL de servidor, autenticación, tarea de sincronización, reintentos ni llamadas a FastAPI. `importSnapshot` y `reportSyncFailure` están definidos para una integración futura y carecen de llamadas en producción. La validación de Internet por Android no comprueba que FastAPI sea accesible.
- La UI permite consultar y alternar el estado de productos guardados. Quedan pendientes el alta, la edición y el borrado desde la app, así como la selección de hogar, la sincronización y el tratamiento de conflictos.

## Implicaciones para la integración con FastAPI

Aspectos para revisar entre FRONT y BACKEND conforme al [contrato](API_CONTRACT.md) y al [protocolo propuesto](SYNC_PROTOCOL.md):

- Definir IDs de producto estables que Android pueda representar como cadenas opacas. Acordar cómo se tratarán los IDs de ejemplo al vincular la app a un hogar y si el orden de presentación forma parte del snapshot. Si los IDs solo son únicos dentro de un hogar, la caché que abarque varios hogares deberá incorporar ese ámbito a la clave.
- Definir el alcance por hogar y la semántica de snapshot completo, lista vacía y productos ausentes. La importación debe recibir IDs únicos, nombres no nulos y valores booleanos de `purchased`. Una respuesta parcial o fallida debe distinguirse de un snapshot completo vacío. Si se prevén varios hogares en el dispositivo, el esquema local necesitará separar sus datos mediante una migración.
- Antes de activar el reemplazo remoto automático, diseñar una cola SQLite duradera que registre el cambio y el valor local en la misma transacción. Enviar el valor final de `purchased` y un ID de operación, acordar idempotencia y confirmaciones, y conservar o reaplicar cambios pendientes al importar el snapshot.
- Acordar orden, revisión, resolución de conflictos, borrados, rechazos y reintentos. En Android queda por incorporar el permiso `INTERNET`, el cliente HTTP y la gestión de sesión y sincronización. La arquitectura compartida prevé HTTP para desarrollo local y HTTPS para producción. La disponibilidad del servidor se comprobará mediante el resultado de las peticiones.

## Verificación

Se inspeccionaron el código Java, el manifest, la configuración Gradle, los recursos XML y las referencias a los puntos de integración. [ShoppingListDatabaseTest](../ShoppingList-Android/app/src/androidTest/java/com/example/shoppinglist/ShoppingListDatabaseTest.java) comprueba la persistencia de marcado y desmarcado, la reversión ante IDs duplicados y la persistencia de un snapshot vacío. Las pruebas acceden a SQLite directamente y no cubren el ViewModel, los avisos de la UI ni el intercambio con un servidor.

- `:app:testDebugUnitTest` pasó con 1 prueba y 0 fallos. La prueba unitaria existente no cubre la lógica de la lista.
- `:app:connectedDebugAndroidTest --offline` pasó con 4 pruebas y 0 fallos en el emulador de API 37, incluidas las 3 pruebas de SQLite.

## TASK-006 · Cliente REST aislado

[ShoppingListApi](../ShoppingList-Android/app/src/main/java/com/example/shoppinglist/ShoppingListApi.java) ofrece dos llamadas síncronas para un hilo de trabajo. `getProducts()` consulta el catálogo y `setPurchased(id, purchased)` envía el estado final. Ambas devuelven un `ShoppingListSnapshot` inmutable, con versión global `long` y productos `ShoppingItem` en el orden de la respuesta. El cliente solo acepta un `200` con JSON válido, conserva los IDs como `String` y distingue estado HTTP, timeout, fallo de red y respuesta inválida. Un fallo de transporte durante PATCH deja incierto el resultado. El cliente no reenvía PATCH ni sigue redirecciones.

La URL se configura en la compilación con `-PshoppingListServerUrl=<origen>`, o al construir el cliente mediante `ShoppingListApi(String)`. El origen incluye esquema, host y puerto si corresponde. La compilación debug usa `http://10.0.2.2:8000` por defecto, que apunta al loopback del equipo anfitrión desde el emulador Android. En Android, el HTTP de depuración se limita al alias del emulador y a hosts de loopback. Release requiere un origen HTTPS explícito. [Red del emulador Android](https://developer.android.com/studio/run/emulator-networking-address) · [Configuración de seguridad de red de Android](https://developer.android.com/privacy-and-security/security-config)

El cliente usa el permiso `INTERNET`. La interfaz y el ViewModel aún no lo invocan. SQLite sigue siendo la única fuente de datos visible. La integración posterior debe comparar y guardar la versión al importar, registrar la primera vinculación en la misma transacción según DEC-013 y gestionar las operaciones locales antes de activar la importación automática.

Las pruebas del cliente usan JUnit 4 y MockWebServer en la JVM. Verifican la petición y la respuesta HTTP sin depender del entorno FastAPI, un emulador o SQLite. Las pruebas instrumentadas existentes siguen cubriendo la persistencia SQLite. [ShoppingListApiTest](../ShoppingList-Android/app/src/test/java/com/example/shoppinglist/ShoppingListApiTest.java) · [Contrato REST](API_CONTRACT.md)
