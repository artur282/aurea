# Release v1.5.2 — Piper, biblioteca completa y lectura sincronizada

Publicada el 2026-12-06 desde `main`.

## Qué cambia

### Voz y conversión

- **Kokoro 82M se retira.** Ocupaba 132 MB para tres voces y no compensaba. El
  catálogo queda en **7 paquetes VITS/Piper int8** monohablantes (5 es-ES, 2
  es-MX); la provisión instala `vits-piper-es_ES-davefx-medium-int8`. Una
  carpeta con `voices.bin` se marca como paquete retirado y no se intenta
  montar como Piper.
- **Conversión en paralelo.** Un `TtsEnginePool` mantiene dos motores (uno en
  equipos de RAM baja) y el conversor sintetiza por ventanas, ensamblando por
  índice. El diagnóstico separa síntesis, codificación y construcción del motor.
- Medido en el S23 sobre 8 capítulos: RTF medio **0,143** (antes 0,185), con
  **0,117–0,128** en capítulos largos (≈1,5×). La codificación pesa 15,8 s de
  52,3 s de pared y es el cuello siguiente. Pico nativo 1424 MB con los dos
  motores, aceptado por decisión de producto.

### Biblioteca

- La rejilla **es la biblioteca**: un libro empezado ya no desaparece de «Tus
  Documentos» para vivir solo en el carrusel. El carrusel es un atajo y su
  tarjeta abre el detalle; el botón circular reproduce.
- Cada tarjeta muestra su **avance de escucha** (barra y porcentaje) y un
  **botón de escucha** sobre la portada cuando ya hay audio, sin entrar al
  detalle. «Tus Documentos» lleva contador.
- Los **anclados** van primero en cualquier orden y hay chip «Anclados».

### Reproductor y lectura

- La **carátula ya no se sale de su caja**: dejaba el título encima de la imagen
  y tapaba la fila «Portada | Read-along», que quedaba inaccesible.
- **Read-along plegable**: entra con el riel, el transporte y las acciones
  ocultos, y una píldora centrada los muestra u oculta, sin tapar texto.
- El **lector resalta el párrafo que suena** y trae a la vista el que quedó
  fuera de pantalla; tocar un párrafo reproduce desde su primera frase.

## Instalación

Misma firma que v1.5.1, así que se instala encima sin desinstalar.

## Verificación

- Tests JVM: **934** verdes (`:core` 245 · `:tts` 43 · `:data` 80 · `:app` 566).
- Prueba en emulador (API 37, `lite_phone_37`): importación por carpeta,
  conversión, escucha, read-along plegable y lector con resaltado.
- `./gradlew :app:assembleRelease`: OK. ABI `arm64-v8a`.

## Release

Publicada como [v1.5.2](https://github.com/artur282/aurea/releases/tag/v1.5.2).

APK release arm64-v8a: **57.535.779 bytes**, sha256
`67ec5067b43a8e0dc403f3015ea4d719ecae57de676d57613b5ae9f1daa922e7`.
Firmado con `CN=Aurea Release`, el mismo certificado que v1.5.1
(`8D:7F:11:EB:…:92`).
