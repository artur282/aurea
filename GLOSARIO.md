# GLOSARIO — audilibros

> Cada término que aparece en `PLAN.md` y `ARQUITECTURA.md`, explicado en castellano y sin dar por sabido nada. Si algo de aquí no lo entiendes, ese es el hueco a leer antes de la fase correspondiente.

## Kotlin y proyecto

| Término | Qué es |
|---|---|
| **JVM** | La máquina virtual de Java. Kotlin compila a código que corre en ella. Permite que una parte del proyecto (`:core`) se ejecute **en el PC** sin Android, y por eso se puede testear en segundos |
| **Gradle** | La herramienta que compila el proyecto Android y descarga las dependencias. Se configura con ficheros `.gradle.kts` |
| **Módulo** | Una carpeta del proyecto que se compila como una pieza aparte (`:app`, `:core`…). Menos módulos = menos fricción |
| **AAR** | Un fichero `.aar` es un paquete de código Android (equivalente a un `.jar` pero con recursos y librerías nativas). El motor de voz llega así |
| **`.so` / ABI / `jniLibs`** | Las `.so` son librerías compiladas para una arquitectura concreta (ABI). Tu S23 es **arm64-v8a**. `jniLibs/` es la carpeta donde se colocan para que Android las cargue |
| **JNI** | El puente para llamar desde Kotlin a código nativo (C/C++). El motor de voz lo usa por debajo |
| **`minSdk` / `targetSdk`** | Versión mínima de Android que soporta la app (26 = Android 8) y versión para la que está desarrollada (36) |
| **AGP / KSP / Compose BOM** | El plugin de Gradle para Android, el procesador de anotaciones (lo necesita Room) y el fichero que fija la versión coherente de toda la UI Compose |
| **KGP (Kotlin Gradle Plugin)** | El plugin que hace que Gradle compile Kotlin. Desde **AGP 9** viene **incorporado**: ya **no** se aplica `org.jetbrains.kotlin.android` (hacerlo rompe el build con un error explícito). Para usar una versión de Kotlin distinta a la que trae AGP (2.2.10) hay que declararla en el bloque `buildscript` del `build.gradle.kts` raíz |
| **R8** | El optimizador/compresor de código del build de release |

## La app

| Término | Qué es |
|---|---|
| **Jetpack Compose** | El sistema moderno de UI de Android: describes la pantalla en Kotlin en vez de escribir XML |
| **Room** | La base de datos SQLite de Android. Aquí guarda libros, capítulos, progreso, marcadores y estadísticas |
| **DataStore** | Almacén de ajustes (clave-valor). Aquí van velocidad por defecto, límite de caché, tema… |
| **WorkManager** | El programador de trabajos en segundo plano de Android. Aquí encola la conversión **por capítulo** |
| **Servicio en primer plano** | Un proceso que sigue vivo con la app en segundo plano, a cambio de mostrar una notificación permanente |
| **`mediaProcessing`** | El tipo de servicio en primer plano específico para **convertir medios**. La plataforma lo permite un máximo de **6 h por cada 24 h** |
| **`mediaPlayback`** | El tipo de servicio para **reproducir**. Es lo que hace que el audio siga con la pantalla apagada |
| **Media3 / ExoPlayer / MediaSessionService** | La librería de reproducción de Android, su motor, y el servicio que sostiene la sesión de audio (controles, auriculares, coche) |
| **SAF** | El selector de ficheros del sistema. Es cómo la app importa tus libros **sin pedir permisos peligrosos** |
| **ML Kit** | Las librerías de machine learning de Google. Solo se usará **OCR** en v2 |

## Audio

| Término | Qué es |
|---|---|
| **PCM** | El audio en bruto: muestras de sonido sin comprimir. Es lo que produce el TTS |
| **Opus / Ogg** | El formato de audio comprimido elegido. **Ogg** es el contenedor, **Opus** el códec. ~14 MB por hora |
| **AAC / M4A** | El formato de reserva para móviles sin encoder Opus (Android 8 y 9) |
| **`MediaCodec` / `MediaMuxer`** | Las APIs de Android para **codificar** audio y para **empaquetarlo** en un fichero |
| **`AudioTrack`** | La clase que reproduce audio. Aquí se usa con un buffer grande y propias frases precargadas para que no haya huecos |
| **Sidecar** | Un fichero `.json` que acompaña al audio y guarda, frase por frase, en qué milisegundo empieza y termina. Es lo que hace posible el read-along |
| **RTF** | *Real-Time Factor*: cuánto tiempo de CPU hace falta para generar un segundo de audio. **Menos de 1 = más rápido que escuchar**. El medido en Pi 4 es 0,357 |
| **Gapless** | Reproducción sin silencios entre pistas |

## Voz

| Término | Qué es |
|---|---|
| **TTS** | *Text-To-Speech*: convertir texto en voz |
| **Kokoro-82M** | Modelo de voz elegido (≈82 M parámetros, multiidioma, Apache-2.0). 3 hablantes en español |
| **sherpa-onnx** | El runtime que ejecuta Kokoro (y otros modelos) en Android, con AAR oficial |
| **VITS** | Arquitectura de los modelos Piper que el proyecto ya no usa; Kokoro es otra arquitectura |
| **`tokens.txt`** | La tabla que convierte cada fonema en el número que entiende el modelo |
| **`espeak-ng-data`** | Los datos de **G2P** (grafema → fonema): las reglas que convierten letras escritas en sonidos. Sin esto, el modelo no sabe leer |
| **`speaker_id`** | En un modelo con varias voces, el número que elige cuál suena. `es_ES-sharvard-medium` tiene 2 |
| **Diccionario de pronunciación** | Una tabla de reemplazos para forzar cómo se dice una palabra ("Fulgrim" → "Fúlgrim") |
| **Utterance (frase)** | **La unidad de trabajo de todo el proyecto**: se convierte, se marca en el tiempo y se resalta de frase en frase |
| **Read-along** | Ver el texto resaltado exactamente mientras se escucha, y poder tocar una frase para saltar a ella |

## Conceptos del plan

| Término | Qué es |
|---|---|
| **Caché / desalojo LRU** | Los capítulos ya convertidos se guardan hasta un límite; cuando se llena, se borra **lo más antiguo ya escuchado** |
| **Anclar un libro** | Marcarlo para que su audio **nunca** se borre automáticamente |
| **Reanudable** | Que una conversión interrumpida continúe donde quedó en vez de empezar de cero |
| **RTF / fase / criterio de aceptación** | Cada fase del plan se cierra solo cuando se cumple una condición **medible**; si no se mide, no está terminada |
| **GPL-3.0** | La licencia elegida para el repo. Obligatoria en la práctica porque `espeak-ng` (dentro del stack sherpa-onnx) es GPL-3: si se distribuye, el código que lo usa también debe ser GPL |
| **In-process** | Que el motor de voz corra **dentro** de la app, y no en el servicio de voz del sistema. Es la diferencia entre que se corte o no con la pantalla apagada |
