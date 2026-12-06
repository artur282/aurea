# Voz automática al instalar

Objetivo: que una instalación nueva quede operativa sin pasos manuales de voz y
que ninguna conversión pueda arrancar sin una voz provisionada. Rama `main`,
release `v1.2.0`. Runner: Gradle.

## Specs

- **S1** Al arrancar sin ninguna voz instalada, la app descarga sola la primera
  voz Kokoro española del catálogo (`ef_dora`) y muestra el progreso en la
  biblioteca, con botón de reintento si falla.
- **S2** Sin voz válida no se encola ninguna conversión: biblioteca, detalle,
  importación automática, cola global y pantalla de conversión quedan
  bloqueados y explican el motivo.
- **S3** El detalle muestra un aviso fijo mientras la voz se prepara y lo
  oculta al terminar; la conversión se habilita en ese momento.
- **S4** Las descargas de voz se serializan para que la automática y la manual
  no compartan el archivo parcial.
- **S5** Suites JVM verdes y APK debug arm64 publicado como `v1.2.0`.

## Tasks

- [x] T1 Provisor app-scoped + descarga automática y estado observable — S1
- [x] T2 Guarda central en `ConversionQueue` (`vozDisponible`) — S2
- [x] T3 Bloqueo y mensajes en biblioteca, detalle y conversión — S2
- [x] T4 Aviso fijo en el detalle y banner de progreso en biblioteca — S1/S3
- [x] T5 Mutex de descargas + test de la guarda — S4/S5
- [x] T6 Tests, versión 1.2.0 y release — S5

## Log

- **L1** (2026-12-05) Pedido del usuario: «Por defecto no hay una voz instalada
  que al instalar la aplicación automáticamente se instale una voz. Además se
  está permitiendo empezar una conversion sin todavía tener una voz instalada.
  Haz la correcciones haz la apruebas sube los cambios y haz un nuevo release».
- **L2** (2026-12-05) El usuario eligió auto-descarga al primer arranque en vez
  de incluir los ~126 MB dentro del APK.
- **L3** (2026-12-05) Implementado: `ProvisionamientoDeVoz` app-scoped,
  banner en biblioteca, aviso fijo en detalle, guarda en la cola y en los
  ViewModels, mutex de descargas. Verificado en AVD: el banner muestra el
  progreso y el detalle indica que la conversión espera a la voz.
