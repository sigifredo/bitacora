# Bitácora para Android

Versión propia en `android/VERSION` y registro de cambios en `CHANGELOG.md` (independientes del backend y el frontend).

Cliente nativo (Kotlin + Jetpack Compose) de la API de Bitácora para Android 16 o superior. Usa la misma sesión por cookie y la cabecera `X-Requested-With: fetch` que el frontend web.

## Compilar

La carpeta `android/` se abre con Android Studio (JDK 17+, Android SDK 36); al sincronizar genera el wrapper de Gradle. Por línea de comandos, con Gradle instalado: `gradle assembleDebug`, y el APK queda en `app/build/outputs/apk/debug/`. Las pruebas, que corren en la JVM sin dispositivo, se lanzan con `gradle testDebugUnitTest`.

## Uso

La app se conecta a `https://bitacora.sigifredo.dev` y en la pantalla de acceso solo pide usuario y contraseña. La dirección se fija al compilar (`app/build.gradle.kts`); para desarrollar contra otro servidor se pasa como propiedad, incluido el prefijo si lo hay: `gradle assembleDebug -PserverUrl=http://10.0.2.2:8000` (desde el emulador, esa dirección es el equipo anfitrión). Solo una compilación contra un servidor `http://` permite tráfico sin cifrar.

## Alcance

Inicio y cierre de sesión y tablero de inicio. Tareas: «Pendientes» con filtros por texto, proyecto, fase y responsable, árbol de proyectos con progreso, tablero por fases (una página por fase, con «Mover a» en cada tarea), tabla de tareas con opción de incluir subproyectos, y alta, edición y borrado de tareas con checklist, responsable y fecha. Finanzas personales con la misma cobertura que la web: cuentas, movimientos, presupuesto, recurrentes, metas, categorías, reportes y la pestaña «Finanzas» de cada proyecto. Las finanzas requieren un servidor 0.10 o posterior, y las cuotas de préstamos en «Próximos pagos» y las tarjetas del tablero, uno 0.11 o posterior.

Quedan fuera la gestión de fases, proyectos, usuarios y contraseña, el uso sin conexión y las notificaciones.
