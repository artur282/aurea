# Release v1.5.1 — APK firmado

Publicada el 2026-12-06 desde `main`.

## Motivo

v1.5.0 se publicó con el APK **debug**. Esta versión configura la firma release
y publica el APK firmado. No hay cambios funcionales respecto de v1.5.0.

## Firma

- Keystore: `~/.android-keys/aurea-release.jks` (fuera del repo).
- Credenciales: `release-signing.txt` en la raíz del repo, **ignorado por git**.
- Alias: `aurea`.
- Certificado SHA-256:
  `8D:7F:11:EB:2F:76:3C:EE:A8:B3:FD:00:3B:FB:94:B2:31:10:4A:88:07:9C:5D:3A:C3:33:7B:2E:E4:16:CB:92`.

**Backup obligatorio:** si se pierde el keystore no se pueden publicar
actualizaciones de la app instalada (Android rechaza una firma distinta).

## Instalación

El APK anterior está firmado con la debug key, así que Android **no permite
instalarlo encima**. Una sola vez:

```bash
adb uninstall com.artur282.aurea
adb install aurea-v1.5.1-release-arm64-v8a.apk
```

## Verificación

- `./gradlew :app:assembleRelease`: OK.
- `apksigner verify --print-certs`: OK, firmante `CN=Aurea Release`.
- ABI: solo `arm64-v8a`.
- Tests JVM: 931 verdes; `lintDebug` sin errores.

## Release

Publicada como [v1.5.1](https://github.com/artur282/aurea/releases/tag/v1.5.1).
APK release arm64-v8a: **57.519.395 bytes**, sha256
`612bf90a0e3a1abf4590100c3e2275be82d18dc7723ff5fba447963c91179af1`.
