# Preview releases

Preview APKs are debug-signed so they can be installed beside a production
build later. Production signing is a 1.0 requirement and stays outside the
repository.

## Build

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

The script rejects an APK when any of these checks fail:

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
