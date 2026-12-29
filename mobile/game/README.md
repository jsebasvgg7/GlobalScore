# GlobalScore Game — entorno aislado

`game` contiene el código del futuro modo carrera. `gameSandbox` es una aplicación
Android independiente (`me.globalscore.game.sandbox`), instalable junto a GlobalScore.
No depende de `shared`, no registra notificaciones ni comparte la sesión de la app.
El código del juego vive en commonMain; inicialmente solo se configura Android.

La configuración se lee exclusivamente del archivo local ignorado
`.env.bold-test.local` de la raíz. Requiere `VITE_SUPABASE_URL` y
`VITE_SUPABASE_ANON_KEY` del proyecto de test `gagshqbqyrxdobfmmuog`.
No usa `.env`, variables de entorno ni propiedades del cliente original.
La compilación rechaza otro proyecto, claves ausentes y claves JWT con rol distinto
de anon. Las claves públicas publicables también están admitidas.

## Estado actual — 17 de diciembre de 2026

KOPA funciona en el sandbox independiente. El flujo de creación es acceso → zona
Game → elegir región → escoger equipo → girar ticket y confirmar → carga → Club.
Se escoge un club existente; ya no se crea un equipo desde cero.

Las cinco ligas tienen 14 clubes y 210 jugadores cada una: Spain, Anglo, Germa,
Calcio y Jogo League. Total: **70 equipos y 1.050 jugadores**. Los catálogos viven
en `src/commonMain/composeResources/files/kopa/players/{spain,anglo,germa,calcio,jogo}.json`.
Cada club tiene 15 jugadores: 2 PT, 4 DF, 5 MC y 4 DC, con dorsal, posición,
media base y proyección aprobados. Los datos se consultan sin internet.
Los homónimos se distinguen mediante identificadores de catálogo y de ejecución;
no se debe exigir que los nombres sean únicos globalmente.

Club permite ir a Team desde **Preparar partido** y desde el nav. Team incluye
Plantilla, Formación y Mentalidad, media efectiva del equipo, posición en liga y
el trofeo de la liga de la carrera en el botón Jugar. Los cinco trofeos están en
`src/commonMain/composeResources/drawable/kopa_*_league_trophy.png`; el recurso
original de Jogo se llama `doc/KOPA/trofeos/joga-league.png` en la raíz del proyecto.

La preparación permite intercambiar titular/suplente en cualquiera de los dos
órdenes, recolocar titulares y reordenar suplentes. En la cancha, el portero solo
se intercambia por portero. La selección usa un marcador pequeño sobre la cabeza;
los nombres cortos aparecen centrados debajo del jugador. Las posiciones ajenas
reducen la media efectiva y afectan al motor v3 y a la media del equipo.
La proyección se almacena, pero aún no hay progresión automática.

El botón **Jugar** de Team abre la previa: alineación, Jugar partido o Simular
partido. Las carreras KOPA nuevas tienen 26 jornadas de ida y vuelta y un máximo
de 15 simulaciones por temporada. Las carreras anteriores conservan sus 13 jornadas.
El contador se guarda junto al resultado simulado, sin consumirlo de nuevo al
reintentar o reabrir. El partido dirigido muestra cada minuto de 0′ a 90′, permite
pausar y cambiar entre ×1/×2 desde la esquina superior derecha de los sucesos.
Plantilla permite sustituir; Formación y Mentalidad permiten ajustes con el reloj
pausado. El resultado se confirma antes de avanzar la jornada.
El motor y la interfaz anterior del prototipo ya existen; no confundir su estado
con el del nuevo recorrido de KOPA. Configuración incluye borrado de carreras y
respaldos con confirmación. Las carreras guardadas conservan sus jugadores,
alineación, orden de suplentes, progreso y partidos activos al incorporar catálogos;
las nuevas usan las plantillas aprobadas. No se reemplazan plantillas antiguas.

### Pantallas de partido — operación del 17 de diciembre

Archivos nuevos: `ui/KopaMatchPreviewScreen.kt`, `ui/KopaMatchScreen.kt` y
`src/commonTest/kotlin/me/globalscore/game/KopaMatchFlowTest.kt`.
El reloj conserva los doce tramos deportivos del motor y avanza visualmente cada
minuto: los sucesos se resuelven al alcanzar el siguiente tramo. Se persiste el
minuto exacto; recuperar el encuentro lo deja en pausa. ×1 dura aproximadamente
60 segundos más las escrituras locales; ×2 reduce a la mitad las esperas.
El tablero presenta goles y cambios reales del motor, incluyendo quién entra y
quién sale. No se agregan tarjetas ni fechas ficticias.

La revisión visual y la ejecución en teléfono quedan pendientes para Sentryx.
No se ha generado APK, ejecutado Run ni realizado cambios remotos en esta operación.

### Última verificación y forma de trabajar

Verificado al integrar Jogo: **113 pruebas host aprobadas, cero fallos, errores u
omisiones**, y compilación Kotlin de gameSandbox correcta. Se probaron las 14
nuevas carreras de Jogo, homónimos, medias, intercambios, guardado y compatibilidad
con carreras anteriores. Los cuatro JSON anteriores permanecieron idénticos por
SHA-256. No se generó APK, no se hizo Run y no se recompiló la app original.
La revisión visual de las últimas integraciones queda para Sentryx en Android Studio.

Desde `mobile`, para repetir pruebas y compilar sin generar APK:

```sh
./gradlew :game:testAndroidHostTest :gameSandbox:compileDebugKotlin --console=plain
```

Sentryx hace el Run en Android Studio. No ejecutar `assembleDebug`, `installDebug`,
compilación Kotlin/JS, commits, push ni despliegues sin autorización específica.
Antes de modificar, seguir el protocolo MAGI y recibir `MAGI, EXECUTE` para el
alcance propuesto. La actualización de estos documentos no volvió a ejecutar la
compilación ni las pruebas; registra los resultados de la integración de Jogo.

### Próxima sesión

- Recoger el resultado del Run y la revisión visual de Germa/Jogo y sus trofeos.
- Revisar en Android Studio la previa y el partido dirigido/simulado, incluidos
  sustituciones, pausa, ×2, recuperación y regreso al Club.
- Revisar balance de medias y penalizaciones con las plantillas reales antes de
  cerrar el equilibrio. Progresión, fichajes, copas y torneo entre regiones siguen pendientes.
- Completar la prueba real de sesión revocada en Supabase test (fase 04B).
- La integración en la app original sigue pendiente; trabajar en el sandbox.

### Referencias de implementación

- `data/KopaCatalog.kt` y `data/KopaPlayer.kt`: carga y conversión del catálogo.
- `ui/KopaNewCareerFlow.kt`, `KopaRegionScreen.kt`, `KopaTeamScreen.kt` y
  `KopaLoadingScreen.kt`: selección de región, equipo y carga.
- `ui/KopaCareerScreen.kt` y `KopaTeamScreenPage.kt`: Club y preparación Team.
- `domain/MatchEngine.kt`: motor v3 y adaptación a posiciones.
- `career/CareerCodec.kt`: persistencia compatible con jugadores y reglas anteriores.
- `presentation/PlayerNames.kt`: nombres cortos sin modificar los JSON.
- `src/androidHostTest/kotlin/me/globalscore/game/`: pruebas de catálogo,
  jugadores de las cinco ligas, preparación, almacenamiento y carreras.

Los apartados de verificación del 11 de diciembre que siguen son históricos;
no implican nuevas instalaciones, pruebas remotas o compilaciones de androidApp.

No aplicar migraciones generales ni desplegar funciones para esta fase.
Las futuras migraciones del juego deben revisarse y aplicarse solo en test.

## Fases

- [ ] 00: entorno aislado, compilación y validación en dispositivo.
- [x] 01: definición del juego.
- [x] 02: arquitectura y datos del prototipo, definidos en [DESIGN.md](DESIGN.md).
- [x] 03: prototipo de partido; validación manual confirmada por Sentryx.
- [ ] 04: carrera y guardado.
- [ ] 05: identidad y presentación.
- [ ] 06: progresión y logros.
- [ ] 07: validación para pruebas.
- [ ] 08: copa y campeonato entre regiones.

## Plan de la fase 04

El diseño de temporada y persistencia está en [CAREER.md](CAREER.md).

- [x] Diseñar liga de catorce clubes, trece jornadas a una vuelta y contratos de guardado.
- [x] 04A: implementar carrera y recuperación local; pruebas automáticas completas.
- [x] 04A: validación manual aceptada por Sentryx; confirmó funcionamiento y terminó noveno en una temporada.
- [x] 04B: cliente de sincronización, separación por cuenta y SQL de test implementados.
- [x] 04B: SQL aplicado por Sentryx en test; cuenta de test y estado «Sincronizado» confirmados por él.
- [x] 04B: aislamiento A/B confirmado por Sentryx; B no muestra la liga de A y A la conserva al regresar.
- [x] 04B: lectura y recuperación desde la nube confirmadas por Sentryx en otro celular; apareció su carrera terminada en noveno puesto.
- [x] 04B: conflicto observado por captura; Sentryx confirmó tres copias recuperables y propagación de Jornada 3/13 al primer celular tras conservar la versión del segundo, con estado sincronizado.
- [x] 04B: Sentryx confirmó arranque con sesión guardada sin red y posterior sincronización, sin errores.
- [ ] 04B: verificar tratamiento de sesión revocada.
- [x] 04B: Sentryx aceptó la corrección de copias tras probarla manualmente, sin problemas reportados.

La entrega 04A implementa carrera y persistencia local. No crea tablas remotas.

### Sincronización por cuenta — 04B

Instrucciones y límites en [CLOUD.md](CLOUD.md). El invitado se conserva separado;
su vinculación requiere confirmación explícita. Cada cuenta tiene archivos propios,
línea base y copias recuperables. No se sobrescriben cambios simultáneos sin elección.
La sincronización se realiza desde Inicio, con reintento en primer plano; el juego
y guardado local siguen disponibles sin conexión.

Verificación histórica de 04B: 54 pruebas Kotlin sin fallos, ambas apps compiladas y prueba SQL en
PostgreSQL temporal de RLS, concurrencia y revisiones. Sentryx informó después que
aplicó el SQL en test, accedió con una cuenta nueva y vio «Sincronizado». La aplicación
remota fue manual. Sentryx confirmó después recuperación en el segundo celular,
aislamiento A/B, resolución de conflictos y arranque sin red. Queda pendiente el
caso de sesión revocada; la corrección de copias fue aceptada manualmente.

Cliente instalado y arranque sin sesión verificado en teléfono. El guardado de
invitado conservó la misma huella antes y después de la actualización.

Corrección de copias: deduplicación por contenido sin borrar archivos existentes,
identificación estable por fecha y progreso, vista previa de solo lectura y
recuperación que bloquea la sincronización automática de forma persistente. Se
compara explícitamente con la nube antes de decidir qué conservar. No se permiten
recuperaciones vacías ni se crean copias por recuperar un contenido ya activo.
Instalada en celular 1: nueve archivos conservados sin cambios por SHA-256,
mostrados como cuatro versiones. No se recuperaron datos durante la comprobación.
Actualizar también el segundo celular antes de probar el nuevo flujo.

### Liga y guardado local

Región y club del catálogo, catorce equipos por liga, 26 jornadas, 182 partidos y clasificación
por puntos, diferencia y goles a favor. Los empates exactos comparten puesto.
Se pueden conservar varias carreras; crear una no elimina las anteriores.

Cada jornada se confirma como una sola actualización: el encuentro del usuario y
seis partidos entre rivales. Los clubes de IA usan entrenador automático en ambos
lados. Localías repartidas seis/siete por club, sin bonificación deportiva.

El guardado privado en `files/game-careers/` utiliza JSON versionado, escritura
temporal con sincronización y renombrado, y copia anterior recuperable. Se guarda
alineación, semilla, cada tramo y sustitución antes de continuar. Si falla una
escritura, se detiene el avance y se ofrece reintentar. Un archivo corrupto permite
recuperar la copia anterior con aviso; puede faltar el último avance. Una versión
incompatible no se sobrescribe automáticamente.

La carrera sobrevive al cierre del proceso y se recupera en pausa. Borrar datos o
desinstalar elimina el guardado local. La recuperación por cuenta requiere que
exista una copia sincronizada en test; los respaldos locales también se pierden.
Los amistosos siguen sin guardado. El formato conserva una vuelta en las carreras
antiguas y utiliza dos vueltas en las nuevas carreras KOPA. Copa y KOPA siguen
reservadas para una entrega futura, sin mezclarse con el calendario de liga.

Código: `career/CareerState.kt` (calendario, clasificación y avance),
`career/CareerCodec.kt` (formato y contrato), `AndroidCareerStore.kt` en androidMain,
`presentation/MatchController.kt` y `ui/CareerScreen.kt`. Las pruebas de carrera
están en `CareerTest.kt` y `CareerStoreTest.kt`.

Verificación histórica de 04A: 31 pruebas sin fallos, incluyendo motor, calendario de
100 temporadas, temporada completa, recuperación exacta del partido, archivo
corrupto, fallo de escritura y aislamiento de versiones. Ambas apps compilan.

Instalación y apertura de esta entrega observadas en el teléfono. Android denegó
la inyección de toques por ADB (`INJECT_EVENTS`), de modo que no se comprobó allí
el recorrido de creación y recuperación del partido. No se cambió esa restricción.

Sentryx confirmó después que funciona y que completó la liga en noveno puesto.
La aceptación manual se registra a partir de su reporte; no es una comprobación
automatizada del recorrido en dispositivo.

Pasos para repetir la comprobación manual:

1. En el prototipo anterior, crear temporada y preparar y dirigir la primera jornada.
   En el flujo KOPA, Jugar desde Team abre la previa para dirigir o simular.
2. Dejar avanzar un tramo, hacer una sustitución y pausar.
3. Forzar la detención del sandbox desde los ajustes de Android, sin borrar datos.
4. Abrirlo: debe recuperar el mismo marcador, tramo, energía y cambios, en pausa.
5. Terminar y confirmar la jornada: deben aparecer siete resultados y una sola
   actualización de puntos. Reabrir debe conservar la jornada siguiente.
6. Crear otra carrera y comprobar que la anterior sigue disponible.

## Verificación del entorno — 2026-12-11

- [x] Módulos separados sin dependencia de shared.
- [x] Configuración local exclusiva de globalscore-test.
- [x] Compilación debug de gameSandbox y androidApp correcta en una misma ejecución.
- [x] Caché de configuración de Gradle almacenada correctamente.
- [x] APK del sandbox con identificador propio, host de test y sin el host de producción.
- [x] Conexión pública de Auth y apertura del sandbox: confirmadas por Sentryx
  mediante captura del teléfono. El HTTP 526 observado aquí no se reprodujo allí.
- [ ] Confirmar que la app original sigue abriendo en el mismo teléfono.

La fase 00 sigue pendiente de la última verificación. No se aplicaron
migraciones ni se modificaron datos remotos durante esta preparación.

## Prototipo de partido — fase 03

La primera ronda de ajustes del motor está descrita en [BALANCE.md](BALANCE.md).
El prototipo del 11 de diciembre usaba el motor v2, con rematadores individuales
y tácticas verificadas en escenarios de remontada y protección de ventaja. El
motor actual es v3; conserva las reglas v2 para partidos activos antiguos.

Implementado: dos clubes con quince jugadores, selección de seis titulares,
formaciones 2–2–1 / 2–1–2 / 1–2–2, tres tácticas, energía, tres sustituciones sin
reingreso, reloj ×1/×2, pausa, eventos, estadísticas y resultado rápido.
La pizarra recoloca fichas al cambiar formación; sus flechas son instrucciones.
No representa el movimiento de jugadores durante jugadas reales.

El partido dirigido dura sesenta segundos a ×1 o treinta a ×2, sin contar pausas.
Los paneles de táctica y sustituciones pausan el reloj. Al salir a segundo plano
se requiere reanudar explícitamente. El estado vive en un ViewModel y no tiene
guardado duradero tras terminar el proceso. Los valores de equilibrio son iniciales.

Verificado el 11 de diciembre:

- [x] Dieciocho pruebas del motor, sin fallos, incluidos lotes de equilibrio reproducibles.
- [x] Compilación debug del sandbox y de la aplicación original.
- [x] Instalación del sandbox y apertura observada en el teléfono conectado.
- [x] Ambos modos, sustituciones y pausa: Sentryx informó que todo funciona correctamente.
- [x] Segundo plano y reanudación: confirmados por Sentryx.
- [x] Evaluación manual del prototipo por Sentryx, sin problemas reportados.

Fase 03 completada con la confirmación manual de Sentryx del 11 de diciembre.
La rotación no fue confirmada por separado. El equilibrio sigue siendo provisional.
Para repetir la comprobación:

1. Toca una ficha y elige un suplente; cambia de formación y táctica.
2. Pulsa **Dirigir**. Prueba pausa y ×2; abre **Táctica** y comprueba que se pausa.
3. Toca fichas para hacer tres cambios. No debe permitir un cuarto ni reingresos.
4. Sal a Inicio de Android y vuelve: debe esperar a **Continuar**.
5. Termina el encuentro, prepara otro y prueba **Resultado rápido**.

El comando vigente de pruebas y compilación sin APK está al inicio del documento.
Los pasos de Dirigir/Resultado rápido de este apartado corresponden al prototipo
anterior. La interfaz KOPA actual usa la previa y el tablero descritos al inicio.

## Verificación de la operación de partido — 17 de diciembre de 2026

Ejecutado después de los cambios:
`./gradlew :game:testAndroidHostTest :gameSandbox:compileDebugKotlin --console=plain`.
Resultado: BUILD SUCCESSFUL; 118 pruebas, cero fallos, errores u omisiones.
Incluye temporada completa de 26 jornadas, localías invertidas, quince simulaciones
persistidas con rechazo del intento dieciséis, prevención de doble consumo,
90 minutos consecutivos con recuperación exacta y compatibilidad con guardados
sin contador ni minuto explícito. El avance minuto a minuto y el resultado rápido
producen el mismo estado final y cronología si no interviene el usuario.

La revisión visual, pausa/×2 y recorrido completo en teléfono quedan pendientes
del Run de Sentryx en Android Studio. Sin APK, Kotlin/JS, ejecución de la app,
commit, push, despliegue ni cambios remotos. Copa y KOPA siguen pendientes.
