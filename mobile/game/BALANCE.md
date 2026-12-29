# Motor v2 — primera ronda de equilibrio

Verificación del 11 de diciembre de 2026. Resultados de simulación, no de usuarios
reales. Sentryx confirmó posteriormente las pruebas manuales del prototipo,
sin problemas reportados, cerrando la fase 03 el 11 de diciembre.

## Cambios

- El rematador se selecciona ponderando posición en la formación, ataque y energía.
  Los atacantes tienen mayor participación; los porteros no rematan.
- La precisión y definición dependen del ataque efectivo del rematador contra el
  portero contrario, no de la fuerza ofensiva colectiva.
- Más ocasiones y mayores tasas base de precisión/definición.
- Defensiva: generación ×0,75 y protección ×1,35; ofensiva: ×1,25 y ×0,75.
  El desgaste no cambia. Los multiplicadores afectan a ocasiones, no a goles.
- Azar separado por equipo y tramo: una ocasión de un lado no consume las
  extracciones del otro. Ambos modos siguen utilizando el mismo motor.
- advance y finish permiten desactivar el entrenador rival en pruebas. La
  aplicación mantiene el entrenador automático activado en ambos modos.

## Comparación con v1

Cinco mil semillas (0–4999) por escenario, mismos equipos y alineaciones. El
equipo del usuario mantiene su táctica y no hace cambios; el rival sí reacciona.
Se ejecutaron trece escenarios, 65.000 partidos, incluyendo cinco niveles de
calidad, tres tácticas, tres formaciones y dos cruces de equipos muy desiguales.
Algunos escenarios repiten la configuración equilibrada como referencia.

| Indicador: media 70 contra 70, equilibrado | v1 | v2 |
| --- | --- | --- |
| Goles totales por partido | 1,426 | 3,362 |
| Resultados 0–0 | 21,20% | 7,48% |

| Táctica del usuario, media 70 contra 70 | Gana | Empata | Pierde | Goles propios/rivales |
| --- | --- | --- | --- | --- |
| Defensiva | 29,98% | 36,78% | 33,24% | 1,504 / 1,503 |
| Equilibrada | 29,84% | 33,66% | 36,50% | 1,650 / 1,712 |
| Ofensiva | 28,40% | 31,88% | 39,72% | 1,745 / 1,915 |

Ofensiva crea más ocasiones y expone al equipo a más tiros rivales. No es una
bonificación global de victoria. Estas tasas no aíslan el efecto del entrenador.

## Pruebas situacionales sin entrenador automático

Cinco mil semillas por condición, desde el tramo nueve, con energía completa y
equipos equivalentes. Son estados construidos para aislar tácticas, no una muestra
de partidos que hayan llegado naturalmente a ese marcador.

- Ganando 1–0: defensiva conserva la victoria en 69,02%; ofensiva, en 62,90%.
- Perdiendo 0–1: ofensiva alcanza empate o victoria en 35,70%; defensiva, en 30,78%.
- Equipos iguales y sin entrenador: 1.592 victorias propias y 1.652 rivales en
  5.000 partidos; 1.756 empates. Esto permite separar el cálculo del rival que
  cambia jugadores y táctica.
- Mil comparaciones extra conservan igualdad exacta entre rápido y doce avances
  dirigidos, incluyendo semillas negativas.

## Límites

Con medias 87 contra 47, el fuerte gana aproximadamente 97–98% según el lado.
La diferencia de calidad es muy decisiva en ese extremo y debe revisarse cuando
se definan las dificultades de la carrera. No se promete un equilibrio definitivo.

La evaluación manual fue aceptada por Sentryx. El equilibrio no es definitivo. No se
modificaron datos remotos ni la aplicación original.

Para repetir las pruebas mantenidas:

```sh
cd mobile
./gradlew :game:testAndroidHostTest :gameSandbox:assembleDebug :androidApp:assembleDebug
```
