# Fase 04B — sincronización en test

Cliente y SQL implementados; verificaciones locales completas. Sentryx confirmó
la aplicación manual del SQL en globalscore-test, acceso con una cuenta nueva y
estado «Sincronizado» en la app. No se ejecutó SQL remoto desde este entorno.
Sentryx también confirmó el aislamiento entre A y B en el teléfono: B no muestra
la liga de A y A la conserva al volver. Confirmó además que la carrera terminada
en noveno puesto apareció en otro celular al acceder con A y sincronizar, validando
lectura y recuperación desde la nube. Una captura confirmó conflicto tras avanzar
distinto sin red en ambos celulares. Sentryx confirmó tres copias recuperables y
que, al conservar la versión del segundo, el primero pasó a Jornada 3/13 y estado
sincronizado. En esa prueba inicial se confirmó la existencia de las copias;
la aceptación del flujo corregido se registra en la sección final de este documento.
Sentryx confirmó también el arranque con sesión guardada sin red y posterior
sincronización, sin errores. Queda pendiente comprobar el tratamiento de sesión revocada.

## Aplicar exclusivamente a test

Archivo: `mobile/game/database/test/001_career_cloud.sql`.

1. Abrir SQL Editor del proyecto **globalscore-test** y verificar su referencia:
   `gagshqbqyrxdobfmmuog`.
2. Ejecutar únicamente ese archivo. No ejecutar db push ni migraciones generales.
3. Confirmar `public.game_career_saves` y la función
   `public.save_game_careers(bigint,jsonb)`.

El SQL no puede comprobar por sí solo el identificador del proyecto alojado desde
una sesión administrativa genérica. La comprobación de destino es del operador;
el cliente Android sí permanece fijado al proyecto de test. El script se probó
repetido en PostgreSQL temporal y no modifica tablas de predicciones.

## Cuenta y datos locales

Iniciar sesión desde la pantalla principal del sandbox con una cuenta existente
en **Auth del proyecto de test**. Registro y recuperación de contraseña no forman
parte de este paso. No compartir contraseñas en el chat ni usar cuentas de producción.

El SDK conserva la sesión dentro del paquete independiente del sandbox. Se restaura
sin renovación automática de red, permitiendo abrir el guardado sin conexión. Antes
de cada consulta/escritura remota se renueva la sesión y se verifica el UUID antes
y después. Una sesión revocada puede requerir salir y volver a iniciar sesión.

El invitado conserva `files/game-careers/`. Cada cuenta usa archivos propios en
`files/game-careers/accounts/<auth-uuid>/`. Salir vuelve al invitado sin borrar las
carreras de la cuenta. Iniciar sesión no importa ni sube el invitado automáticamente.

Para vincular la liga existente, elegir **Vincular carreras de invitado** y confirmar
el correo de destino. El original se conserva. Si ya existe un identificador igual,
se rechaza la importación sin reemplazarlo.

## Sincronización

Se sincroniza el conjunto de carreras como un documento. La revisión remota es
independiente de las revisiones de temporada. Se conserva una línea base local:
última revisión remota y contenido reconocido.

- Contenido igual: reconocer revisión sin reescribir las carreras.
- Solo cambia el teléfono: subir mediante comparación de revisión.
- Solo cambia la nube: descargar conservando copia local si tenía carreras.
- Cambian ambos o se enlazan dos versiones diferentes sin línea base: conflicto.
- Desaparece un guardado reconocido: conflicto, sin borrado ni recreación automática.

Una respuesta perdida tras subir se recupera al reintentar comparando contenido.
Una revisión obsoleta nunca fuerza la escritura. Los metadatos se actualizan después
del guardado; si fallan, el siguiente intento compara de nuevo.

En un conflicto se elige **Mantener la de este teléfono** o **Usar la de la nube**.
Antes se archivan las versiones con carreras que todavía no tengan una copia.
Si otro dispositivo cambia la nube mientras se decide, se pide una nueva elección.

Las copias se identifican por contenido SHA-256, fecha y resumen de progreso.
La selección de carrera no crea otra versión si los datos de las temporadas son
iguales. Se agrupan duplicados antiguos sin borrar o reescribir ninguno de sus
archivos. Los archivos vacíos o ilegibles se conservan; no pueden recuperarse para
vaciar las carreras. No se generan copias nuevas de guardados vacíos.

**Ver copia** abre una vista previa sin modificar datos. Recuperar solo es posible
si el contenido es diferente y contiene carreras. Primero se conserva la versión
actual y se escribe `recovery.json` con una protección pendiente, después se cambia
el guardado local. Si falla esa escritura, la protección permanece. Repetir la misma
recuperación no genera archivos ni cambia la carrera.

Una recuperación pausa la sincronización automática, también tras reiniciar o
volver a iniciar sesión. **Revisar nube** solo compara: si hay diferencias se debe
elegir explícitamente cuál conservar, aunque la nube no haya cambiado desde la
última sincronización. La protección solo se elimina al reconocer una copia igual
o completar esa elección. Abrir una vista previa también pausa el reintento
automático mientras se revisa.

Los cambios locales quedan pendientes. Se puede pulsar **Sincronizar** o esperar al
reintento cada treinta segundos en la pantalla principal, en primer plano. No se
sincroniza en medio de un partido ni se detiene su reloj para esperar a la red.
Durante una operación de sincronización se bloquean las acciones sobre las carreras.
Sin conexión se conserva el guardado local y se informa del error o estado pendiente.

Esta entrega resuelve conflictos sobre el documento completo, sin fusionar temporadas.
Las copias locales no se purgan automáticamente ni se suben a la nube. No hay ranking
competitivo basado en estos datos calculados por el cliente.

## Base de datos

Tabla `game_career_saves`: owner_id (PK y FK a auth.users), revision, payload y
updated_at. Schema y versión del motor viajan dentro de payload.

RLS limita SELECT al propietario. Anon no tiene acceso. Authenticated no puede
insertar, actualizar ni eliminar directamente. La RPC usa auth.uid(), sin aceptar
un propietario como argumento, y compara la revisión dentro de una escritura atómica.
Valida versiones, estructura básica y tamaño; CareerCodec valida las reglas completas
al recuperar. El cliente no lleva claves administrativas.

## Verificación

Desde la raíz del repositorio:

```sh
python3 mobile/game/tests/career_cloud_sql_test.py
```

Desde mobile:

```sh
./gradlew :game:testAndroidHostTest :gameSandbox:assembleDebug :androidApp:assembleDebug
```

54 pruebas Kotlin: motor, liga, almacenamiento, decisiones de sincronización,
aislamiento de invitado/dos cuentas, líneas base y copias tras reiniciar instancias.
Incluyen no duplicación, conservación de archivos antiguos, vista previa sin
escritura, recuperación repetida, copia vacía, fallo de escritura y bloqueo de
subida de una recuperación después de reiniciar el almacenamiento.
La prueba SQL crea PostgreSQL temporal sin conexiones remotas y verifica RLS,
denegación a anon, escritura por RPC, propietario inmutable, revisión obsoleta,
dos escritores simultáneos y payload inválido. Ambas apps compilan.

Esto no sustituye las siguientes pruebas de Supabase Auth y PostgREST reales:

Instalación y arranque sin sesión comprobados en el teléfono: pantalla de invitado
y formulario de cuenta visibles. La huella SHA-256 del archivo de invitado antes
y después de actualizar coincide. La sesión y el primer estado «Sincronizado»
fueron confirmados posteriormente por Sentryx, sin compartir sus credenciales.

1. Aplicar SQL solo a test e iniciar sesión con A.
2. Vincular invitado y sincronizar; comprobar escritura y posterior lectura de la
   fila propia. No basta con comprobar conectividad pública de Auth.
3. Salir y comprobar invitado. Entrar con B: no deben aparecer las carreras de A.
4. Entrar con A desde otro dispositivo/instalación independiente y recuperarlas.
   No borrar datos del único dispositivo que contiene copias locales.
5. Generar cambios distintos sin red en ambos; al reconectar debe aparecer conflicto,
   conservar copias y respetar la elección explícita.
6. Reiniciar sin red con sesión guardada, abrir la carrera local y después sincronizar.
   Comprobar también cierre de sesión y sesión revocada.

La fase 04B continúa abierta hasta completar estas verificaciones remotas.

## Corrección de recuperación de copias — 11 de diciembre

El diagnóstico del celular 1 encontró nueve archivos con cuatro contenidos
distintos. Recuperar creaba copias repetidas y la numeración cambiaba; una versión
restaurada podía publicarse en el reintento automático. Esa anomalía se corrigió
con deduplicación, vista previa e intención de recuperación persistida.

La compilación corregida se instaló en el celular 1. Las nueve huellas SHA-256 de
los archivos existentes coinciden antes y después; no se eliminó ni restauró
ninguna copia durante la comprobación. La interfaz muestra cuatro versiones
agrupadas. Sentryx confirmó después su aceptación manual de la corrección, sin
problemas reportados. Las regresiones de recuperación y protección persistente
pasan en pruebas host; su reporte no detalla cada acción por separado.
El segundo celular necesita el APK actualizado antes de continuar esas pruebas.


## KOPA dentro de GlobalScore Android

La app original reutiliza la sesión de GlobalScore. Para verificar el guardado
entre teléfonos en globalscore-test, aplicar en ese proyecto
`supabase/migrations/202612290001_kopa_career_saves.sql` desde la raíz del
repositorio y usar `androidApp` con `-PsupabaseEnvFile=.env.bold-test.local`.
La migración conserva los guardados existentes y agrega
`save_hosted_game_careers`, que exige que la cuenta esperada coincida con la
sesión que escribe. El sandbox conserva su función de guardado original.

Abrir Juegos con la misma cuenta de prueba en ambos teléfonos. En el primero,
crear una carrera y avanzar hasta un partido dirigido. Esperar a que Ajustes
muestre «Sincronizado» y abrir Juegos en el segundo. Comprobar la carrera y el
punto de reanudación. Repetir con cambios sin conexión y luego con cambios
distintos en ambos dispositivos. Verificar que «Revisar guardados» permite
resolver el conflicto y que otra cuenta ve sus propios guardados.

GlobalScore Android admite los proyectos de prueba y producción. Para activar
producción, aplicar únicamente `supabase/migrations/202612290001_kopa_career_saves.sql`
en el proyecto `auquyjigjceqzwpjbbff` antes de distribuir una versión con
sincronización. Verificar la subida de una carrera local, su recuperación en un
segundo teléfono con la misma cuenta y el acceso aislado con otra cuenta. Los
guardados de prueba permanecen en globalscore-test.
