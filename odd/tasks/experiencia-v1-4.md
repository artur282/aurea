# Experiencia inmersiva v1.4

Rama experiencia-v1-4, issue #9. Runner Gradle.

## Specs

- S1 Dedo Libre: al arrastrar el texto del read-along el auto-scroll se pausa
  y queda pausado; aparece un botón flotante «Volver al audio actual» que
  reanuda el seguimiento y hace scroll al párrafo activo. No debe volver solo
  a los 4 s.
- S2 Tap-to-seek: tocar una frase mueve el cabezal al startMs exacto; ya existe
  y se debe conservar.
- S3 Ergonomía del lector: hoja rápida dentro del lector con tamaño,
  interlineado, margen lateral y paleta (Papel, OLED puro, Sepia, Alto
  contraste), persistida en DataStore.
- S4 Estado de capítulo: en el índice del reproductor, un check/indicador
  discreto distingue listo para reproducir de pendiente.
- S5 Smart Rewind: al reanudar tras más de 10 minutos de pausa (o reconexión
  de auriculares), retroceder 3–5 s o al inicio de la frase actual; una pausa
  corta no rebobina.
- S6 Modo Bolsillo: botón de candado en el reproductor que pone fondo negro
  puro, brillo al mínimo y sólo dos controles gigantes (play/pausa y −15 s);
  salida deliberada.
- S7 Hero «Seguir escuchando»: nombre del capítulo, tiempo restante ajustado a
  la velocidad actual y botón de play directo.
- S8 Filtros de continuidad: En curso, Por empezar y Terminados además de los
  existentes.
- S9 Háptica: TextHandleMove al deslizar el progreso por marcas y al cambiar
  velocidad en pasos de 0,05×.
- S10 Ola 2: vista previa de voz antes de convertir, historial de saltos y
  orden manual de sagas; documentar el motivo de la postergación.

## Tasks

- [x] T1 Read-along, lector y paletas — S1–S3 (agente A)
- [x] T2 Reproducción: rewind, bolsillo y háptica — S5, S6, S9 (agente B)
- [x] T3 Biblioteca: hero, estados y filtros — S4, S7, S8 (agente C)
- [x] T4 Integración, tests, docs y commit — suite completa
- [ ] T5 Ola 2 pendiente — vista previa de voz, historial de saltos, orden manual

## Log

- L1 (2026-12-06) Pedido del usuario: ola de lectura y seguimiento
  inmersivo, reproducción para movimiento, biblioteca/continuidad y
  micro-interacciones. El detalle completo está en el mensaje del hilo; esta
  ola implementa S1–S9 y deja S10 documentada.
- L2 (2026-12-06) Integración cerrada: 821 tests JVM verdes (1 skipped) y
  `:app:assembleDebug` OK. Se actualizaron los tests viejos del auto-scroll y
  se eliminó el shim `porToque`/`vencerPausa`. Documentación en
  `docs/experiencia-v1-4.md`. Commits en `experiencia-v1-4`; no se mergeó ni
  publicó release en esta ola.
