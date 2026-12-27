# Building

## Requirements

- **JDK 17.** The Android Gradle Plugin will not run on anything older.
- **Android SDK** with platform 37 and build-tools 37 or newer.
- No Android Studio needed; the Gradle wrapper is checked in.

Point the build at your SDK once, in `local.properties` (git-ignored):

```properties
sdk.dir=/path/to/Android/Sdk
```

## Build

```bash
./gradlew test             # the JVM unit tests, including the layout audit
./gradlew assembleDebug    # debug APK, signed with the local debug key
./gradlew assembleRelease  # release APK
```

The APK lands in `app/build/outputs/apk/release/`.

Without a release key the release build produces an **unsigned** APK, which
Android refuses to install. That is deliberate: somebody who only wants to read
the code should not need a key.

## Signing a release build by hand

```bash
./gradlew assembleRelease \
  -Doepl_store_file=/path/to/release.jks \
  -Doepl_store_password=... \
  -Doepl_key_alias=... \
  -Doepl_key_password=...
```

The same four values can be given as the environment variables
`OEPL_KEYSTORE`, `OEPL_KEYSTORE_PASSWORD`, `OEPL_KEY_ALIAS` and
`OEPL_KEY_PASSWORD`, which is how the build server hands them over.

`OEPL_VERSION_CODE` and `OEPL_VERSION_NAME` override the version. A local build
without them is `1` / `1.0`, which is what a build nobody published should be.

## The release workflow

`.github/workflows/release.yml` builds on every push, runs the tests, and on the
default branch publishes a signed release so the newest APK is one click away.

It needs four repository secrets (*Settings → Secrets and variables → Actions*):

| Secret | What it is |
|---|---|
| `KEYSTORE_BASE64` | the keystore file, base64 encoded |
| `KEYSTORE_PASSWORD` | its password |
| `KEY_ALIAS` | the key alias inside it |
| `KEY_PASSWORD` | that key's password |

To produce the first one:

```bash
base64 -w0 release.jks          # Linux
certutil -encode release.jks out.txt   # Windows, then strip the header lines
```

The workflow checks the signature of what it built against a pinned certificate
digest and fails rather than publish an APK signed with a different key - because
a changed key means every installed copy needs an uninstall before it can update.
If you fork this and sign with your own key, put your own digest in the
`EXPECTED=` line.

## Tests

```bash
./gradlew test
```

The interesting one is the layout audit: it draws every card layout at every
panel geometry in the catalogue - over eight thousand cards - and fails on ink
outside the card, on text drawn on top of text, and on an appointment listed
twice. It runs against the real clock, so it reaches states at dusk that it does
not reach at noon.
