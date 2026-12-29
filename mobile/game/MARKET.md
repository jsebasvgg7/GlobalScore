# Mercado de KOPA

Guía de diseño e implementación. Describe el mercado jugable de KOPA y las comprobaciones pendientes.

## Ventana de mercado

La ventana depende de la fecha de la carrera. Ambos extremos están incluidos.

| Ventana | Apertura | Último día |
|---|---|---|
| Verano | 1 de julio | 31 de agosto |
| Invierno | 1 de enero | 1 de febrero |

El presupuesto inicial se puede usar en el primer verano. Al terminar una temporada se acreditan el ingreso base y los premios una sola vez. Se actualizan la edad y la media de los jugadores al comenzar la siguiente temporada. El calendario pasa al 1 de julio y Trade abre para ese verano.

Si el siguiente partido salta desde antes de enero hasta el comienzo del año o más adelante, la carrera se detiene primero el 1 de enero para permitir fichajes. Puedes volver a Club y continuar jugando durante ambas ventanas. Después del último día, Trade queda en consulta hasta su próxima apertura.

Las valoraciones de los jugadores y los requisitos del comprador se fijan al abrir cada ventana. En invierno se conserva el saldo y se reinician los bloqueos de intentos. Un fichaje se incorpora a la plantilla vigente antes del siguiente partido. Los resultados, goles y asistencias anteriores permanecen asociados al club con el que se registraron. La ventana y las operaciones se conservan al cerrar la app.

Los guardados que tenían abierta la antigua ventana entre temporadas pueden terminarla y comenzar el verano con sus fichajes, monedas e ingresos acreditados. En esa primera transición se conservan también los intentos ya realizados.

El límite actual es de diez temporadas. La carrera termina al finalizar la décima.

## Estrellas y precio de los jugadores

La valoración parte de la media actual. Si el potencial supera esa media, se añade una parte de la diferencia según la edad. El resultado se redondea al entero más cercano.

| Edad | Parte de la diferencia entre potencial y media |
|---|---:|
| Hasta 23 años | 25 % |
| De 24 a 28 años | 10 % |
| Desde los 29 años | 0 % |

| Valoración redondeada | Estrellas | Precio |
|---:|---:|---:|
| 64 o menos | ★ | 1 moneda |
| 65–71 | ★★ | 2 monedas |
| 72–79 | ★★★ | 3 monedas |
| 80–87 | ★★★★ | 4 monedas |
| 88 o más | ★★★★★ | 5 monedas |

Un jugador de 22 años con media 78 y potencial 90 obtiene una valoración de 81 y cuesta 4 monedas. Un Mbappé de 37 años con media 83 también cuesta 4, porque a esa edad se usa su media actual. Si baja a 79 antes de la siguiente ventana, pasa a costar 3. La valoración se recalcula al abrir cada mercado.

## Prestigio y economía de los clubes

El prestigio inicial sale de la media redondeada del sexteto titular inicial. Se guarda como un atributo propio del club. Durante la carrera podrá evolucionar por resultados deportivos, con criterios pendientes de balance. La media de referencia para las ofertas se toma de la plantilla al abrir el mercado.

| Media del sexteto titular inicial | Prestigio inicial | Ingreso base si conserva ese prestigio |
|---:|---:|---:|
| 65 o menos | ★ | 1 moneda |
| 66–72 | ★★ | 2 monedas |
| 73–78 | ★★★ | 3 monedas |
| 79–85 | ★★★★ | 4 monedas |
| 86 o más | ★★★★★ | 5 monedas |

Al cerrar la temporada, el club recibe una moneda por cada estrella de su prestigio vigente. Los premios de los títulos se suman a ese ingreso y se acumulan entre sí.

| Trofeo ganado | Premio |
|---|---:|
| KOPA | +5 monedas |
| Liga | +3 monedas |
| Copa | +1 moneda |

Un club de 4 estrellas recibe 4 monedas si no gana un título, 5 si gana la Copa y 8 si gana Liga y Copa. El saldo también aumenta con las ventas. El presupuesto de arranque va aparte. El presupuesto inicial de una a cinco estrellas es de **5, 7, 9, 12 y 15 monedas**, respectivamente.

## Comprar un jugador

Antes de ofertar, el comprador debe tener saldo suficiente, el prestigio exigido y la media mínima de plantilla. La ficha indica el requisito que falte. El límite es de **18 jugadores por club, 6 titulares y 12 suplentes**. Con la plantilla llena el botón dice **Cupos llenos**. Las carreras que superan el límite pueden consultar y vender jugadores y vuelven a poder fichar al bajar de 18. Una oferta bloqueada por requisitos no cuenta como intento.

| Jugador | Precio | Prestigio mínimo del comprador | Media mínima del comprador | Éxito en el mínimo |
|---|---:|---:|---:|---:|
| ★ | 1 | ★ | 55 | 80 % |
| ★★ | 2 | ★ | 62 | 75 % |
| ★★★ | 3 | ★★ | 69 | 70 % |
| ★★★★ | 4 | ★★★ | 76 | 60 % |
| ★★★★★ | 5 | ★★★★ | 83 | 55 % |
| ★★★★★ con media actual superior a 90 | 5 | ★★★★★ | 87 | 55 % |

Cada punto de media que supera el mínimo suma **5 puntos porcentuales**, con un tope de **90 %**. El requisito de élite se comprueba con la media actual del jugador. Una promesa que alcanza cinco estrellas por potencial y tiene media de 90 o menos sigue en la categoría normal.

Una Real Sociedad de 3 estrellas y media 78 puede intentar un fichaje de 4 estrellas con 70 % de éxito. Si tiene media 75 y 5 monedas, sigue sin cumplir los requisitos de un jugador de élite. Un comprador de cinco estrellas y media 91 tendría 75 % de éxito frente a la exigencia de élite de 87.

Al confirmar se guarda el resultado del intento y sus efectos en una sola operación:

- **Éxito.** Se descuentan las monedas del comprador, se abonan al vendedor y se mueve al futbolista entre las dos plantillas.
- **Fallo.** El comprador conserva sus monedas. Ese club no puede volver a intentar fichar al mismo jugador hasta la siguiente ventana. Reiniciar la app o retomar el guardado no elimina el intento registrado.

## Ofertas recibidas y renovación de rivales

Al abrir cada ventana se generan hasta tres ofertas por tus jugadores si hay compradores elegibles. Tú decides si aceptas o rechazas. Al aceptar se vuelven a comprobar la vigencia, la propiedad del jugador, el saldo, los requisitos y la cobertura de las plantillas. Una venta válida mueve al jugador y las monedas de ambos clubes en una operación, sin tirada. Rechazar conserva la plantilla y el saldo. Las ofertas pendientes vencen fuera de su ventana y las resueltas conservan su estado.

Cada rival puede intentar una compra por ventana entre clubes de IA. Prioriza posiciones sin relevo y también puede buscar un jugador que mejore al titular de referencia en al menos tres puntos. Se aplican las reglas de saldo, prestigio, probabilidad, cobertura y cupos. Esta ronda se ejecuta antes de generar tus ofertas y se marca en el guardado para evitar repetirla. Si entras directo a preparar el primer partido, KOPA inicializa el primer verano. Una ventana abierta antes de incorporar la renovación de rivales conserva sus operaciones y aplica la ronda de IA desde la siguiente ventana.

Las transferencias actualizan las plantillas de Liga y KOPA de la temporada activa. El Mercado conserva los cambios de los demás clubes para cuando participen. Las temporadas cerradas conservan sus plantillas y su historial deportivo.

## Pantallas y navegación

| Vista | Comportamiento actual |
|---|---|
| **Selección de club** | Tarjetas agrupadas por prestigio, con desplazamiento horizontal por grupo y confirmación al voltear la tarjeta. |
| **Trade · Mercado** | Saldo, chip de fechas, buscador por nombre completo y filtros por región, posición y estrellas. La lista continua muestra apellidos, posición, media, edad, valor y estrellas. |
| **Ficha del jugador** | Panel flotante con club, media, edad, valor, estadísticas disponibles, cláusula y éxito. Si hay un bloqueo, se explica junto a la cláusula. Los partidos jugados aparecen como **—** mientras falte un registro fiable para el catálogo. |
| **Carrito · Movimientos** | Llegadas y salidas del usuario con escudo, apellido, club, importe con signo, media, posición y fecha. La flecha de llegada va en espejo. Los intentos fallidos de la ventana aparecen aparte, con escudo, apellido, club, media y chips de estado y fecha. |
| **Carrito · Ofertas** | Comprador, jugador, importe, media y fecha. Las pendientes llevan reloj y botones **×** y **✓**. Al decidir aparece la etiqueta de rechazo o aceptación. Las vencidas se muestran sin acciones de decisión. |
| **Apertura y cierre** | Bloque centrado con icono de tienda y **Entrar al mercado**. El cierre muestra la próxima fecha completa si corresponde y desactiva el botón. Hay estados de preparación y reintento. Buscador y filtro permanecen visibles y desactivados mientras la tabla no esté disponible. El carrito sigue accesible. |
| **Estados vacíos** | Búsquedas sin coincidencias con acción contextual para limpiar filtros o consulta, y vistas propias para Movimientos y Ofertas. |
| **Team y Club** | Banco desplazable con **Banco · N/12**. En Club, **Plantilla / Stats** muestra los jugadores sobre 18 y abre Equipo completo. **Objetivos / Trofeos** muestra objetivos completados sobre el total real de la carrera. |

El guardado registra la media y posición al cerrar un traspaso, la media al generar una oferta y la fecha y media al intentar una compra. Las tarjetas muestran **—** cuando falta un dato histórico. Los intentos se reinician al cambiar de ventana y los traspasos confirmados se conservan entre ventanas y temporadas.

## Balance comparativo

Se compararon **40 carreras de 10 temporadas** con Santos, Arsenal y Real Madrid. Cada par usó la misma semilla, los mismos marcadores de liga predefinidos y las mismas reglas de compra y venta del usuario. La prueba mide el efecto del mercado sobre plantillas y saldo bajo esos resultados fijados.

| Resultado | Ritmo actual | Solo cubrir bajas |
|---|---:|---:|
| Fichajes de IA por ventana, promedio general | 48,0 | 0,9 |
| Santos, media de los seis titulares en T4 | 84,52 | 84,45 |
| Santos, monedas en T4 | 12,0 | 12,1 |
| Santos, cupos libres en T4 | 0 | 0 |
| Santos, compras y ventas acumuladas en T4 | 3 y 0 | 3 y 0 |
| Santos, media de los seis titulares en T10 | 77,17 | 77,15 |

En T4, Santos empató en seis semillas y cada ritmo ganó dos. En sus carreras, la variante de solo bajas produjo cero fichajes entre rivales. Se conserva el ritmo actual. Con la estrategia probada, Santos llenó la plantilla pese a tener saldo. La venta voluntaria es una opción para liberar cupos. Un verano con mejoras de titulares y un invierno más selectivo queda como variante por probar.

## Dónde quedamos en esta sesión

- **Último cambio.** Se implementó la tarjeta de **fichaje fallido** según el mockup y se añadieron fecha y media al guardado de cada intento nuevo. Pasó la suite de Android, incluida la lectura de registros anteriores. Falta comparar la tarjeta con el mockup en el teléfono.
- **Probado en el teléfono.** Se comprobaron las ventanas y el flujo de compra. También se recibieron ofertas y se verificó que, al aceptar una, el jugador salió y el movimiento apareció en el carrito.
- **Validación pendiente.** Cargar en otro dispositivo una carrera con una venta y ofertas sincronizadas. Comparar saldo, plantilla, salida en Movimientos y estado de las ofertas con globalscore-test. El contrato de revisiones está en [CLOUD.md](CLOUD.md).
- **Siguiente mejora funcional candidata.** Evaluar la venta voluntaria para liberar cupos. El registro fiable de partidos de otras ligas, la evolución del prestigio, los préstamos, los intercambios y las pujas quedan para operaciones posteriores.
