# Carrera GlobalScore — diseño del primer prototipo

Estado: fase 01 aceptada; fase 02 definida el 11 de diciembre de 2026.
Este documento especifica el prototipo. El motor y recorrido del amistoso se
implementaron en fase 03; Sentryx confirmó las pruebas manuales el 11 de diciembre,
sin problemas reportados. Ver README.md para el alcance de la verificación.

## Alcance

Un amistoso entre dos clubes ficticios, con quince jugadores por plantilla y seis
titulares: un portero y cinco jugadores de campo. No incluye liga, fichajes,
lesiones, tarjetas, progresión, cuentas nuevas ni persistencia remota.

La pizarra muestra posiciones e instrucciones del entrenador. Las fichas se
recolocan al cambiar formación; las flechas ilustran la táctica. No representa
desplazamientos físicos, pases animados ni trayectorias reales del balón.

## Arquitectura y rutas previstas

Todo el prototipo se mantiene en mobile/game. No depende de mobile/shared.
gameSandbox continúa siendo el ejecutable independiente para Android.

Rutas relativas a mobile/game/src/commonMain/kotlin/me/globalscore/game/:

| Ruta prevista | Responsabilidad |
| --- | --- |
| domain/Player.kt | Posiciones, atributos y valoración individual. |
| domain/Team.kt | Plantilla, formación, titulares y validación de alineaciones. |
| domain/MatchState.kt | Tramo, marcador, energía, cambios, estadísticas y eventos. |
| domain/MatchEngine.kt | Resolver un tramo y aplicar instrucciones, sin reloj ni red. |
| domain/OpponentCoach.kt | Decisiones limitadas del rival a partir del estado actual. |
| data/PrototypeTeams.kt | Dos clubes y treinta jugadores ficticios reproducibles. |
| presentation/MatchController.kt | Preparación, pausa, velocidad y avance del partido. |
| ui/PreparationScreen.kt | Elegir titulares, formación, táctica y modo. |
| ui/TacticsBoard.kt | Distribución de fichas y flechas de instrucciones. |
| ui/MatchScreen.kt | Marcador, eventos, energía y controles del entrenador. |
| ui/SubstitutionsSheet.kt | Comparar y sustituir jugadores con el encuentro pausado. |
| ui/MatchResultScreen.kt | Resultado y estadísticas finales. |

GameApp.kt compondrá el recorrido. GameEnvironment.kt conserva exclusivamente
la conexión de test; no interviene en los cálculos del partido.
Estas rutas son un mapa de implementación, no archivos creados en esta fase.

La implementación inicial agrupa los modelos, reglas y entrenador rival en
domain/MatchEngine.kt, y los componentes de interfaz en GameApp.kt para mantener
el prototipo acotado. Los equipos viven en data/PrototypeTeams.kt y el controlador
en presentation/MatchController.kt. MatchEngineTest.kt contiene las pruebas del
motor en commonTest. La extracción de componentes se hará cuando su crecimiento
lo justifique; las responsabilidades anteriores se conservan.

## Datos y reglas de alineación

- Player: identificador estable, nombre, dorsal único dentro del club y posición
  principal (portero, defensa, medio o atacante).
- Jugador de campo: ataque, control y defensa, enteros entre 1 y 100.
- Portero: portería entre 1 y 100; no ocupa puestos de campo en este prototipo.
- Team: identificador, nombre, colores y quince jugadores únicos. Los equipos de
  prueba tendrán dos porteros y trece jugadores de campo.
- Lineup: seis identificadores titulares únicos, asociados a puestos concretos.
  Los nueve jugadores restantes forman el banquillo.
- Formation: 2–2–1, 2–1–2 o 1–2–2, con un puesto adicional fijo de portero.
- Tactic: defensiva, equilibrada u ofensiva; equilibrada por defecto.

La validación rechaza jugadores ajenos, duplicados, plantillas incompletas y
alineaciones sin exactamente un portero. Un jugador de campo puede actuar en
otra línea; sus atributos se evalúan según el puesto ocupado, sin una penalización
adicional oculta. Cambiar formación conserva los seis jugadores y su energía.

Valoración individual inicial, expresada como referencia para la interfaz:

| Posición principal | Ataque | Control | Defensa |
| --- | --- | --- | --- |
| Defensa | 15% | 25% | 60% |
| Medio | 25% | 50% | 25% |
| Atacante | 60% | 25% | 15% |

La valoración del portero es su atributo de portería. La media mostrada del equipo
es la media de las seis valoraciones de sus titulares. No es una probabilidad
de victoria y no sustituye el cálculo por líneas del motor.

## Motor de doce tramos

El motor recibe un estado válido, instrucciones y una fuente de azar con semilla.
Devuelve un nuevo estado y eventos estructurados. No conoce Compose, Supabase,
velocidad de reproducción ni segundos reales. La versión del motor y la semilla
identifican la configuración reproducible de una partida.

Cada tramo representa cinco minutos de un encuentro virtual de sesenta minutos.
En modo dirigido tarda cinco segundos reales a ×1 o 2,5 a ×2. Un encuentro sin
pausas dura sesenta o treinta segundos reales respectivamente. La interfaz separa
minuto virtual y velocidad para evitar confundir ambas escalas.

Orden de resolución por tramo:

1. Aplicar las instrucciones válidas recibidas antes del avance.
2. Obtener la reacción táctica y los posibles cambios del rival.
3. Calcular fortalezas de construcción, ataque y protección de ambos equipos a
   partir de atributos efectivos, posición, distribución y táctica.
4. Estimar la posesión de ese tramo a partir de la construcción de ambos equipos.
5. Resolver hasta una ocasión por equipo, con posibilidad de que ninguno ataque.
6. Resolver cada ocasión como tiro fuera, parada o gol. La definición depende del
   ataque y del portero rival; la protección rival influye en generar la ocasión.
7. Registrar eventos y estadísticas, consumir energía y avanzar el contador.

El orden de evaluación de los equipos no debe otorgar ventaja: los cálculos del
tramo usan una misma instantánea previa. Kiryx y el relato consumen los eventos;
no inventan acciones ni alteran el resultado.

Se calibrarán las probabilidades con lotes reproducibles antes de fijar valores.
Los cocientes de fortaleza estarán acotados: ninguna media garantiza ganar y
ninguna táctica garantiza marcar o impedir goles. Una formación utiliza los
atributos de sus ocupantes por línea, sin bonificación global adicional.

## Táctica, energía y cambios

Valores iniciales para experimentar, todavía pendientes de equilibrio:

| Táctica | Generación propia | Protección propia | Desgaste de campo por tramo |
| --- | --- | --- | --- |
| Defensiva | ×0,75 | ×1,35 | 3 puntos |
| Equilibrada | ×1,00 | ×1,00 | 4 puntos |
| Ofensiva | ×1,25 | ×0,75 | 5 puntos |

Reducir la protección propia facilita las ocasiones del contrario. Los
multiplicadores no modifican goles directamente. El portero pierde un punto de
energía por tramo, independientemente de la táctica.

Todos empiezan con 100 de energía. El rendimiento efectivo multiplica el atributo
por 0,70 + 0,30 × energía/100. La energía se limita a 0–100; no afecta a la media
base mostrada, pero se muestra por separado. Se recupera al iniciar otro amistoso.

Máximo tres sustituciones por equipo. Un suplente entra en el puesto del jugador
retirado con energía completa. Quien sale no puede volver. Cambiar de portero
consume una sustitución y solo admite otro portero. No hay cambios después del
final. Seleccionar jugadores antes del inicio no consume sustituciones.

Abrir táctica, alineación o sustituciones durante el encuentro pausa el reloj y
no consume tramos. Las instrucciones se aplican al siguiente tramo, nunca
reescriben eventos. El estado controla la pausa explícitamente para que cerrar
un panel no reanude un partido que ya estaba pausado por el usuario.

## Dos modos con las mismas reglas

Dirigir permite intervenir entre tramos. La velocidad solo altera el reloj; no
la semilla, el desgaste, los eventos ni las probabilidades. El primer tramo no
se resuelve hasta que pasa su intervalo. No se permite avance simultáneo por
doble pulsación ni otro avance después del tramo doce.

Resultado rápido ejecuta los doce tramos sin esperas. El equipo del usuario
mantiene su táctica inicial y no hace cambios automáticos. La pantalla previa
explica esta condición antes de confirmar. El entrenador rival utiliza las
mismas reglas de reacción en ambos modos y no conoce futuros resultados.

La primera política del rival revisa el marcador a mitad del partido y tras el
tramo nueve: si pierde, juega ofensivo; si gana al final, defensivo; si empata,
equilibrado. Puede hacer hasta tres sustituciones de campo, una por revisión
desde el tramo seis, priorizando jugadores cansados y suplentes adecuados al
puesto. El comportamiento debe ser reproducible y no puede superar los límites
del usuario.

Sin instrucciones del usuario, con la misma semilla y configuración, ambos modos
deben producir idéntico resultado y eventos.

## Estado, ciclo de vida y almacenamiento

El recorrido es preparación → partido → resultado. Resultado rápido recorre
internamente el estado de partido y muestra directamente el resultado.

El controlador será independiente de la composición y conservará el estado ante
recomposición y recreación de pantalla mediante un ViewModel Android. Al pasar a
segundo plano se pausa y requiere reanudación explícita: no simula tiempo ausente.
La tarea del reloj pertenece al controlador y debe ser única y cancelable.

El primer prototipo vive en memoria; no promete recuperar un encuentro después
de que Android termine el proceso. Guardado duradero, sesiones de usuario y
sincronización pertenecen a la fase 04 y necesitarán un diseño de persistencia.
No se enviarán resultados a rankings compartidos: un resultado calculado en el
cliente no sirve como dato competitivo confiable sin validación del servidor.

## Comprobaciones previstas para la fase 03

Pruebas del motor en commonTest, ejecutadas mediante Android host tests:

- Alineaciones inválidas, límites de atributos y distribución de puestos.
- Doce tramos exactos; no avanzar ni modificar un partido terminado.
- Tres cambios como máximo; rechazo de reingreso, duplicados y puestos inválidos.
- Energía acotada y reinicio entre partidos.
- Reproducibilidad por semilla e igualdad entre rápido y dirigido sin intervención.
- Estadísticas coherentes: goles ≤ tiros a puerta ≤ tiros; marcador igual a goles
  registrados; posesión de ambos equipos suma 100%.
- Lotes con semillas fijas: ventaja estadística del equipo superior, ausencia de
  invencibilidad y ausencia de sesgo sistemático por orden de los equipos.
- Efecto de las tácticas en las tasas de ocasiones y desgaste; no exigir victorias
  en una partida aislada como prueba de equilibrio.

Pruebas de interfaz y dispositivo: cambios de velocidad, pausa de paneles,
rotación, segundo plano, sustituciones y recorrido completo de los dos modos.
Comprobar compilación del sandbox y de la app original sin cambiar sus clientes.

## Cierre de fases

Fase 01: reglas conceptuales aceptadas por Sentryx.
Fase 02: responsabilidades, contratos, cálculo inicial, rutas y criterios de
validación definidos en este documento. La viabilidad del comportamiento y del
equilibrio solo se podrá confirmar con el prototipo de la fase 03.

La comprobación pública de Auth y apertura del sandbox fueron confirmadas por
Sentryx con captura en su teléfono. La continuidad de apertura de la app original
en ese mismo dispositivo no fue confirmada explícitamente; fase 00 mantiene ese
pendiente. No crear tablas ni aplicar migraciones como parte de este diseño.
