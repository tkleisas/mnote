# Releases

Preview APKs are debug-signed so they can be installed beside a production
build later. Production signing material stays outside the repository in
`~/.mnote/` and is never committed.

## Production signing

Generate a production keystore and credentials file with restricted permissions:

```bash
mkdir -p ~/.mnote && chmod 700 ~/.mnote
keytool -genkeypair -storetype PKCS12 \
  -keystore ~/.mnote/mnote-release.p12 -alias mnote-release \
  -keyalg RSA -keysize 4096 -validity 10000
```

Put the store path and passwords in `~/.mnote/release.properties` (mode `600`):

```properties
storeFile=/home/<user>/.mnote/mnote-release.p12
storePassword=...
keyAlias=mnote-release
keyPassword=...
```

`app/build.gradle.kts` reads `~/.mnote/release.properties` by default, or the
path from `MNOTE_RELEASE_PROPERTIES` / `-PreleaseProperties=...`. Back up the
keystore and passwords securely; losing them prevents updates to installed
production builds.

Record the certificate SHA-256 in `~/.mnote/release-cert.sha256`:

```bash
keytool -list -v -keystore ~/.mnote/mnote-release.p12 -alias mnote-release \
  | sed -n 's/^[[:space:]]*SHA256:[[:space:]]*//p' | head -1 \
  > ~/.mnote/release-cert.sha256
```

## Build production release

```bash
./gradlew :app:assembleRelease
```

When production signing properties are present, the release APK is signed with
that certificate automatically. `-PpreviewSigning=true` still forces the debug
certificate for preview/CI artifacts.

Release builds enable R8 minification (`isMinifyEnabled = true`) and resource
shrinking (`isShrinkResources = true`). Native libraries are packaged
uncompressed (`useLegacyPackaging = false`) so AGP aligns them for 16 KB page
sizes. Archive `app/build/outputs/mapping/release/mapping.txt` with each release
build and upload it to Play Console for deobfuscation.

## Build Play Store bundle

```bash
./gradlew :app:bundleRelease
```

This produces `app/build/outputs/bundle/release/app-release.aab` signed with the
production upload key when `~/.mnote/release.properties` is present.

## Build preview release

```bash
./gradlew :app:assembleRelease -PpreviewSigning=true
```

This produces `app/build/outputs/apk/release/app-release.apk`. Do **not**
publish `app-debug.apk`; the debug variant contains x86 native libraries and
Compose tooling, and is much larger.

## Verify

```bash
export JAVA_HOME=/path/to/jdk
export ANDROID_HOME=/path/to/android-sdk
scripts/verify-preview-apk.sh \
  app/build/outputs/apk/release/app-release.apk <versionName> <versionCode>
```

For production releases use:

```bash
scripts/verify-release-apk.sh \
  app/build/outputs/apk/release/app-release.apk <versionName> <versionCode>
```

It verifies the package/version, ABIs, no bundled model or debug tooling,
16 KB zip/ELF alignment, and that the APK is signed by the production
certificate recorded in `~/.mnote/release-cert.sha256` (or supplied as the
fourth argument / `MNOTE_RELEASE_CERT_SHA256`).

The preview script rejects an APK when any of these checks fail:

- package is not `dev.mnote.app`;
- version name or code does not match the requested release;
- native ABIs are not exactly `arm64-v8a` and `armeabi-v7a`;
- x86/x86_64 libraries or Compose debug tooling are present;
- ONNX model weights are bundled;
- the APK is not signed with the debug certificate;
- the APK is larger than 120 MiB.

It prints the SHA-256 to use in the release notes. CI runs the same check on
every push.

## Publish

1. Tag the release commit: `git tag -a vX.Y.Z -m "mnote X.Y.Z"`.
2. Push the tag: `git push origin vX.Y.Z`.
3. Create the GitHub release with the verified APK and its SHA-256.
4. Install with `adb install -r` and confirm the version and that existing
   notebooks still open.
