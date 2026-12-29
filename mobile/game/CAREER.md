# Fase 04 — carrera y guardado

Actualizado el 17 de diciembre de 2026. Liga y guardado local (04A) implementados.
Cliente y SQL de sincronización (04B) implementados; Sentryx confirmó aplicación
manual en test, aislamiento entre cuentas, recuperación en otro teléfono,
conflictos y arranque sin red. Sigue pendiente la prueba real de sesión revocada;
ver [CLOUD.md](CLOUD.md). No hay cambios remotos de producción en esta entrega.

El motor actual es v3. Los partidos activos antiguos conservan reglas v2 mediante
`rulesVersion`; el catálogo nuevo no reemplaza los jugadores de carreras guardadas.
El calendario, clasificación y reglas están en `career/CareerState.kt`; la
coordinación está en `presentation/MatchController.kt`. Ver [README.md](README.md)
para el estado de interfaz, rutas y verificaciones vigentes.

## Catálogos y preparación actuales

Las cinco ligas (Spain, Anglo, Germa, Calcio y Jogo) tienen 14 equipos y 210
jugadores por liga: 70 equipos y 1.050 jugadores. Cada plantilla contiene 2 PT,
4 DF, 5 MC y 4 DC. Los archivos offline están en
`src/commonMain/composeResources/files/kopa/players/`: `spain.json`, `anglo.json`,
`germa.json`, `calcio.json` y `jogo.json`. `KopaCatalog.load()` carga los cinco.

Cada jugador guarda `id`, `runtimeId`, `teamId`, `number`, `name`, `position`,
`baseRating` y `projection`. La posición del catálogo usa GK/DEF/MID/ATT.
Los identificadores son únicos; el nombre puede repetirse entre personas distintas,
como Ronaldo de Internacional y Ronaldo de Bahia. No deduplicar por nombre.
Las medias y proyecciones son valores aprobados para KOPA; la proyección puede
ser menor que la base. No hay evolución automática de media implementada todavía.

La carrera nueva toma los 15 jugadores del club elegido y prepara seis titulares
con formación inicial 2–2–1, seleccionando las mejores medias naturales por puesto,
más nueve suplentes. La preparación permite intercambios y orden de suplentes;
el portero solo ocupa su puesto mediante cambio por otro portero. La formación y
mentalidad se guardan. La media efectiva depende del puesto ocupado y la media
del equipo promedia los seis titulares con esas penalizaciones. El motor v3 usa
la adaptación posicional; los partidos antiguos continúan con su versión de reglas.

Las temporadas ya guardadas son la fuente de sus jugadores y progreso. Agregar
catálogos no migra ni regenera sus plantillas: conserva resultados, alineación,
orden de suplentes y partidos activos. `CareerCodec.kt` admite metadatos de jugador
y orden de suplentes opcionales en documentos antiguos. No borrar carreras para
incorporar una liga nueva.

El flujo KOPA es elegir región → elegir equipo → giro de ticket y confirmación →
carga → Club → Preparar partido/Team → previa → dirigir o simular → resultado →
confirmar jornada y volver al Club.

## Primera temporada

Las carreras KOPA nuevas tienen catorce clubes, 26 jornadas de ida y vuelta y siete
partidos por jornada: 182 encuentros, sin descansos. La segunda vuelta invierte
las localías de la primera. Las carreras antiguas conservan una vuelta, trece
jornadas y 91 encuentros; no se regeneran calendarios ni resultados existentes.

Hay un máximo de 15 simulaciones por temporada de liga, compartido entre las dos
vueltas. El resultado completo y el consumo se guardan en una sola escritura.
No se puede simular un encuentro activo ni gastar de nuevo al confirmar, reabrir
o reintentar. Las carreras antiguas sin contador parten de cero. Copa y KOPA son
competiciones futuras; no se crean calendarios ni consumos para ellas todavía.

El reloj dirigido recorre 0′ a 90′, mostrando todos los minutos consecutivos.
Cada tramo deportivo conserva la lógica del motor v3, resuelto al alcanzar su
minuto correspondiente. Se guarda el minuto exacto entre tramos. Pausa y ×1/×2
están disponibles; ×1 utiliza 667 ms de espera por minuto, ×2 la mitad, además
del tiempo de escritura local. Las modificaciones tácticas y sustituciones se
realizan en pausa. Recuperar un partido también exige reanudar.

El usuario elige una de las cinco regiones y un club existente del catálogo.
Nombre, colores de camiseta y escudo Kiryx provienen del equipo. No se ofrece crear
un club desde cero en el flujo KOPA. Los trece adversarios son los demás equipos
de esa región, con sus plantillas aprobadas. El balance con medias reales sigue
pendiente de evaluación manual; no se fuerza una media idéntica para todos.

El objetivo de esta entrega es terminar la liga y aspirar al primer puesto. No se
presenta como si ya existiera la gran final de la visión completa: la copa y el
campeonato entre regiones siguen en la fase 08. Sin fichajes, ascensos, premios,
logros nuevos ni bloqueos por fecha real. El usuario puede continuar cuando quiera.

Tres puntos por victoria y uno por empate. La clasificación ordena por puntos,
diferencia de goles y goles a favor. Si persiste el empate, comparte el puesto
deportivo; el identificador estable ordena visualmente los clubes empatados.
No decide premios ni clasificaciones futuras mediante ese orden técnico.

## Calendario y avance

El generador utiliza el método circular para catorce participantes, sin descansos; en dos vueltas replica
la primera con localías invertidas. La
semilla de temporada fija el orden de los clubes y las semillas de los encuentros.
Se intenta repartir localías; la localía es descriptiva, sin bonificación deportiva.

La carrera muestra jornada actual, próximo rival, clasificación y
resultados de jornadas anteriores. El motor admite dirigir y simular con la alineación propia contra el rival del
calendario. Team conecta esos modos desde su botón Jugar mediante la previa.

Los otros seis partidos de la jornada se resuelven sin esperas. Cada jornada
incluye un partido del usuario y seis encuentros entre rivales.

Los encuentros entre dos equipos de IA aplican entrenador automático a ambos
lados. El equilibrio deportivo con las cinco ligas sigue pendiente de revisión.

Al terminar el partido del usuario se construye la jornada completa pendiente de
confirmación. Sus resultados, clasificación y próximo índice de jornada se guardan
como una sola actualización. No se aplica un resultado dos veces, aunque se pulse
continuar repetidamente o la app se cierre entre pantallas.

La clasificación se deriva de resultados confirmados, no de contadores acumulados
independientes. Se valida que no existan encuentros repetidos ni dos resultados
para el mismo identificador. Una temporada completada queda consultable. Crear
otra requiere una acción explícita y no borra automáticamente la anterior.

## Estado recuperable

CareerSnapshot incluye:

- schemaVersion, engineVersion, careerId, seasonSeed y revision.
- Identidad de clubes, sus quince jugadores y configuración del club propio.
- Calendario, jornadas confirmadas, resultados y jornada pendiente.
- Alineación, formación y táctica preparadas para el siguiente partido.
- Partido activo opcional: semilla, tramo, titulares de ambos clubes, energía,
  sustituciones, retirados, estadísticas, posesión acumulada y eventos.

La energía vuelve a cien entre partidos; no se introduce desgaste entre jornadas.
El estado activo se recupera en pausa, sin simular el tiempo en que la app estuvo
cerrada. La velocidad puede volver a ×1; no cambia las reglas del motor.

La semilla de un partido se guarda antes de iniciarlo y no cambia al reabrirlo.
Se guarda después de cada tramo y cada instrucción confirmada. El reloj espera
la confirmación local antes de avanzar: no basta con guardar al salir de la app,
porque Android puede finalizar el proceso sin ejecutar ese aviso.

La versión del motor identifica las reglas necesarias para continuar el partido.
Un cambio incompatible de versión no descarta una carrera silenciosamente:
requiere migración o una decisión explícita sobre el encuentro pendiente.

## Entrega 04A — liga y guardado local

Toda la lógica de calendario, clasificación y recuperación vive en commonMain.
Un adaptador Android usa almacenamiento privado de gameSandbox y escritura
atómica: primero escribe el nuevo documento y después sustituye el vigente.
Conserva una copia válida anterior para recuperación ante archivo corrupto.

Los datos no se guardan en SharedPreferences de la app original ni se comparten
con ella. No se utiliza código de shared. La interfaz distingue entre guardado,
guardando y error. Si falla el guardado, el resultado no se declara confirmado
y se ofrece reintentar, sin simular de nuevo partidos ya resueltos.

Al abrir: continuar carrera, crear una si no existe o ver temporadas terminadas.
El amistoso actual se mantiene accesible y separado de las estadísticas de liga.
El guardado local sobrevive al cierre del proceso; no promete sobrevivir a borrar
los datos de la aplicación o desinstalarla.

Rutas actuales, relativas a `mobile/game`:

| Ruta | Propósito |
| --- | --- |
| `src/commonMain/kotlin/me/globalscore/game/career/CareerState.kt` | Calendario, clasificación y avance. |
| `src/commonMain/kotlin/me/globalscore/game/career/CareerCodec.kt` | Serialización y compatibilidad de guardados. |
| `src/commonMain/kotlin/me/globalscore/game/career/CareerCloudRepository.kt` | Contratos y sincronización remota. |
| `src/androidMain/kotlin/me/globalscore/game/career/AndroidCareerStore.kt` | Almacenamiento privado y recuperación. |
| `src/commonMain/kotlin/me/globalscore/game/presentation/MatchController.kt` | Coordinación de preparación, partido y persistencia. |
| `src/commonMain/kotlin/me/globalscore/game/ui/KopaCareerScreen.kt` | Pantalla Club. |
| `src/commonMain/kotlin/me/globalscore/game/ui/KopaTeamScreenPage.kt` | Preparación Team y trofeo de liga. |
| `src/commonMain/kotlin/me/globalscore/game/data/KopaCatalog.kt` | Catálogos offline y plantillas nuevas. |

La lógica común no accede directamente al sistema de archivos Android ni utiliza
la sesión de la app original. El sandbox y su almacenamiento permanecen aislados.

## Entrega 04B — sincronización exclusiva de test

Requiere una sesión de Supabase Auth del proyecto globalscore-test. La clave
pública por sí sola no identifica al dueño del guardado. El sandbox debe ofrecer
acceso con una cuenta de test y conservar su sesión exclusivamente dentro de su
paquete. No reutilizar sesiones de producción ni incluir service_role en la app.

Los guardados remotos se vinculan al UUID de Auth, sin depender de perfiles o
tablas de la aplicación original. La implementación usa game_career_saves con
owner_id (clave primaria), revision, payload y updated_at. El payload contiene
schema, engine y el conjunto de carreras de la cuenta.
owner_id referencia auth.users. RLS permite seleccionar solo la fila propia a
authenticated. La escritura se realiza por RPC, sin conceder INSERT/UPDATE/DELETE
directos. No permite acceso a anon ni cambios de propietario.
No se expone como ranking: los resultados siguen calculándose en el cliente.

La escritura remota utiliza revisión esperada: solo actualiza si coincide la
revisión conocida, mediante una operación transaccional con comprobación de
propiedad. Dos dispositivos no deben sobrescribirse silenciosamente. Los estados
de conexión son sincronizado, pendiente, conflicto y error; un HTTP correcto de
Auth no cuenta como prueba de guardado.

Un conflicto conserva ambas versiones recuperables y pide elegir explícitamente.
Cambiar de cuenta no carga ni sube automáticamente la carrera de otro usuario.
Una carrera local sin cuenta se vincula solo por acción explícita. Sin conexión
se conserva localmente y queda pendiente de sincronización.

El SQL de esta fase está en `mobile/game/database/test/001_career_cloud.sql`,
separado del directorio general de migraciones. Fue validado en PostgreSQL
temporal y su aplicación manual en test fue confirmada por Sentryx. No ejecutar db push general ni
aplicar esquemas completos. No hay cambios remotos autorizados para producción.

La aplicación remota exige verificar el proyecto de destino y disponer de acceso
administrativo de test mediante una herramienta adecuada o ejecución manual del
SQL revisado. No se asumirán permisos a partir de la clave pública local.

## Verificación y cierre

04A: comprobar 182 encuentros únicos, 26 jornadas, 26 partidos por club y ausencia
de descansos, con localías invertidas; mantener compatibilidad con las carreras
antiguas de una vuelta; puntuación y desempates; idempotencia; temporada
completa; energía reiniciada; recuperación exacta de partido en pausa; escritura
fallida y archivo corrupto; cierre forzado y reapertura en teléfono.

04B: probar CRUD propio, aislamiento entre dos usuarios, denegación a anon,
propietario inmutable, revisión obsoleta, conflicto entre dispositivos y modo
sin red. Verificar escritura y posterior lectura auténticas en globalscore-test.

En ambas entregas: pruebas del motor existentes y compilación del sandbox y de
androidApp. No cerrar la fase 04 con solo guardado local: requiere también la
recuperación remota y el aislamiento por cuenta verificados en test.

## Cierre de sesión de trabajo — 17 de diciembre de 2026

Las cinco ligas y sus trofeos en Team están integrados. La última integración,
Jogo, terminó con **113 pruebas host aprobadas**, sin fallos, errores ni omisiones,
y `:gameSandbox:compileDebugKotlin` correcto. Incluye 14 nuevas carreras de Jogo,
homónimos independientes, cálculo de medias, intercambios, persistencia y carreras
anteriores de las cinco regiones. Los cuatro catálogos anteriores permanecieron
idénticos por SHA-256. No se generó APK ni se hizo Run; tampoco se recompiló la
app original. Esta actualización documental no repitió pruebas ni compilación.

Comando vigente desde `mobile`, sin generar APK:

```sh
./gradlew :game:testAndroidHostTest :gameSandbox:compileDebugKotlin --console=plain
```

Para retomar:

- Recoger la revisión visual de Sentryx en Android Studio para las últimas ligas.
- Revisar en teléfono el flujo de previa, partido y resultado desde Team.
- Probar sesión revocada real en Supabase test antes de cerrar 04B.
- Revisar balance y definir progresión posteriormente; no implementar aumentos o
  descensos automáticos solo por existir el campo proyección.
- Copas, competición entre regiones e integración en la app original siguen pendientes.

Sentryx realiza el Run. No generar APK, compilar Kotlin/JS, publicar ni hacer
commit/push sin autorización específica. Las modificaciones nuevas requieren el
plan y `MAGI, EXECUTE` del protocolo del proyecto.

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

## Calendario ficticio — 17 de diciembre de 2026

Las jornadas de liga tienen una fecha ficticia estable: la jornada 1 corresponde
al 2 de diciembre de 2026 y cada jornada posterior añade siete días. La jornada 13
es el 24 de febrero de 2027 y la 26, el 26 de mayo de 2027. Ninguna fecha bloquea
el juego ni depende del reloj del teléfono. No se incorporan fechas de Copa o KOPA.

`career/CareerCalendar.kt` calcula las fechas sin cambiar el formato de guardado,
los cruces ni los resultados de carreras antiguas de 13 jornadas o nuevas de 26.
`ui/KopaCalendarScreen.kt` abre el mes de la jornada actual (la última al terminar),
permite navegar meses y seleccionar días. La semana empieza en domingo; los días
con encuentros se marcan aunque ya estén disputados. Próximos partidos muestra
solo los encuentros pendientes del usuario dentro del mes visible, con el local
primero. Una tarjeta alterna entre fecha/equipos y competición/jornada/posiciones.
Las posiciones son las de la tabla actual, no una reconstrucción histórica.

El nav permanece fijo debajo del contenido desplazable. Club, Team, Rank y la
previa permiten acceder a Fechas. Los tickets de la previa y el partido usan la
misma fecha calculada. La selección visual no modifica ni adelanta la temporada.

Verificación de esta entrega: `:game:testAndroidHostTest` y
`:gameSandbox:compileDebugKotlin` completados; 125 pruebas sin fallos, errores ni
omisiones. Incluyen fechas semanales, cambio de año, meses de cinco/seis semanas,
bisiestos, carreras de 13/26 jornadas y partidos pendientes al avanzar o terminar.
La selección y navegación visual requieren Run de Sentryx; no se generó APK.
