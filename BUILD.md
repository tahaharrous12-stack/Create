# BUILD.md — Compilar, firmar y publicar Create

## Requisitos
- JDK 17 (Temurin), Android SDK 35 (`platforms;android-35`, `build-tools;35.0.0`), Gradle 8.10.2.
- `local.properties` con `sdk.dir=/ruta/al/sdk` (o `ANDROID_HOME`).

```bash
gradle wrapper --gradle-version 8.10.2   # una sola vez
./gradlew clean assembleFullDebug        # debug rápido
./gradlew lintFullDebug testFullDebugUnitTest
./gradlew :app:assembleFullRelease       # release firmado
```

Salida: `app/build/outputs/apk/full/release/*.apk` (universal + splits por ABI).

## Keystore de release (NUNCA en el repositorio)

### Crear
```bash
keytool -genkeypair -v \
  -keystore create-release.jks -alias create \
  -keyalg RSA -keysize 4096 -validity 10950 \
  -storetype PKCS12
# Te preguntará dos contraseñas: KEYSTORE_PASSWORD y KEY_PASSWORD (iguales en PKCS12).
```

### Configurarlo (elige una)
- **CI (GitHub Actions)**: secrets `KEYSTORE_BASE64` (el .jks en base64), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. El workflow lo decodifica a `$RUNNER_TEMP`.
- **Local**: en `~/.gradle/gradle.properties` (FUERA del repo):
  ```properties
  create.release.keystorePath=/ruta/absoluta/create-release.jks
  create.release.keystorePassword=****
  create.release.keyAlias=create
  create.release.keyPassword=****
  ```

### Copia de seguridad (crítico)
Si pierdes el keystore no podrás actualizar la app publicada. Guarda **tres copias**:
1. Un disco cifrado (LUKS/KeePass attachment/contraseña fuerte).
2. Un USB físico en otro lugar.
3. Un gestor de secretos (1Password/Vault) con el base64.
Anota también alias y contraseñas. Verifica la copia restaurando el base64 y comparando `keytool -list -keystore`.

### Verificar firma
```bash
$ANDROID_HOME/build-tools/35.0.0/apksigner verify --verbose app/build/outputs/apk/full/release/*.apk
# Alineación 16 KB de las .so:
$ANDROID_HOME/build-tools/35.0.0/zipalign -c -v -P 16 4 <apk> | grep '\.so'
```

## 16 KB (páginas de página grande)
El proyecto no incluye `.so` hoy. Cuando añadas nativas (Chaquopy/Godot):
- AGP ≥ 8.5.1 + compileSdk 35 alinean a 16 KB por defecto con `useLegacyPackaging=false`.
- En CMake/ndk-build añade el linker flag: `-Wl,-z,max-page-size=16384`.
- Verifica siempre con `zipalign -c -v -P 16 4`.

## Errores comunes
| Error | Causa y solución |
|---|---|
| `SDK location not found` | Crea `local.properties` con `sdk.dir` o exporta `ANDROID_HOME` |
| `Unsupported class file major version` | JDK incorrecto: usa 17 (`java -version`) |
| `Duplicate class kotlinx.serialization` | Mezcla de versiones: todo pasa por `gradle/libs.versions.toml` |
| `aapt2: cannot execute` en Linux ARM | AGP trae aapt2 x86_64: compila en PC/CI (o `android.aapt2FromMavenOverride` en Termux) |
| `Execution failed for task :lint` | El pipeline no bloquea por lint (`abortOnError=false`); revisa el informe en `app/build/reports/lint*` |
| `Keystore was tampered with, or password was incorrect` | Contraseña errónea o .jks corrupto: restaura la copia de seguridad |
| R8: `Missing class ...` | Añade `-dontwarn` justoificado en `app/proguard-rules.pro` |

## Publicar
- **GitHub Releases**: sube un tag `v*` (o lanza el workflow a mano). `.github/workflows/release.yml` compila, firma, verifica, calcula sha256 y publica APK + `SHA256SUMS.txt` en la Release.
- **F-Droid**: necesita metadatos (`fdroiddata`) con `versionCode/versionName`, build reproducible y firma propia de F-Droid; prepara el repo público sin blobs binarios (el wrapper jar de Gradle debe generarse, y el índice de toolchains firmado usarse sin claves embebidas privadas). Este repo ya cumple: código 100% fuente, sin `MANAGE_EXTERNAL_STORAGE`, sin trackers.
