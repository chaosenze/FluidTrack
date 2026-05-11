# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & verify

All Gradle commands use the wrapper. Two modules: `:app` (phone, View-based) and `:wear` (Wear OS, Compose).

```sh
./gradlew assembleDebug              # build both modules
./gradlew :app:assembleRelease       # release APK (R8 minify + resource shrink enabled)
./gradlew :app:lintDebug             # lint the phone module
./gradlew :app:test                  # JVM unit tests
./gradlew :app:connectedAndroidTest  # instrumented tests
./gradlew :app:testDebugUnitTest --tests "com.chaosenze.fluidtrack.SomeTest.method"  # single test
```

There is no test code yet — only the scaffolding (`junit`, `androidx-junit`, `espresso-core` aliases) is wired up in `gradle/libs.versions.toml`.

## Toolchain quirks

The build is on **AGP 9.2.1 / Gradle 9.5 / Kotlin 2.3.21 / KSP 2.3.7 / compileSdk 37**. This combination has several non-obvious gotchas — preserve these when editing build files:

- **No `kotlin-android` plugin.** AGP 9.0+ has built-in Kotlin support; applying `org.jetbrains.kotlin.android` is a hard build error. The catalog has no `kotlin-android` alias by design. The Compose plugin (`kotlin-compose`) is still applied explicitly in `wear/build.gradle.kts`.
- **KSP2 only.** Setting `ksp.useKSP2=false` in `gradle.properties` will break the build (KSP1 was removed in 2.3.7).
- **compileSdk = 37 needs a suppress flag.** AGP 9.2 officially supports max API 36.1. `gradle.properties` carries `android.suppressUnsupportedCompileSdk=37`. Removing it triggers a build warning.
- **All versions live in `gradle/libs.versions.toml`.** No hardcoded coordinates in module build files — the IDE lints them and we keep it that way.

## Architecture in one screen

**Phone (`:app`)** — single-activity (`MainActivity`) with ViewBinding (no Compose on the phone side, despite what README says). MVVM via `MainViewModel : AndroidViewModel` exposing `StateFlow`s. Room database `fluid_track.db` with a single `FluidEntry` entity. UI collects flows inside `repeatOnLifecycle(STARTED)` so background work stops when the activity isn't visible.

**Wear (`:wear`)** — Compose UI in `WearMainActivity`. State is held as activity-level `mutableStateOf` fields rather than a ViewModel (works, but does not survive configuration changes — acceptable on watches). The activity registers as `MessageClient.OnMessageReceivedListener` in `onResume` / unregisters in `onPause`.

**Phone↔Wear protocol** — Wearable Data Layer (`MessageClient`). Payloads are `WearPaths.SEP`-delimited (`|`) UTF-8 strings, not protobuf/JSON. The summary payload format is:

```
intakeMl|outputMl|lastIntakeTime|lastIntakeAmount|lastOutputTime|lastOutputAmount
```

Watch finds the phone via `CapabilityClient` on `WearPaths.PHONE_CAPABILITY` (`"fluidtrack_phone"`), then falls back to any connected node. Phone advertises that capability via `wear.xml` resources — both modules declare the capability so the runtime can pair them.

### WearPaths is duplicated, not shared

There are **two separate `WearPaths` objects** despite identical content:

- `app/.../com/chaosenze/fluidtrack/common/WearPaths.kt` — phone-side
- `wear/.../com/chaosenze/fluidtrack/wear/common/WearPaths.kt` — wear-side

Different packages. README claims it's "shared" — it isn't. Any constant changed in one must be changed in the other, or the message protocol silently breaks. Don't refactor one without the other.

## Where the surface area is

- **Adding a new wearable message path** — add the constant to *both* `WearPaths` files, add an `<intent-filter>` with matching `<data android:pathPrefix="…">` to the receiving side's manifest (split each `<data>` attribute onto its own tag — lint enforces this), and handle the path in `WearListenerService.onMessageReceived` (phone) or `WearMainActivity.onMessageReceived` (wear).
- **Adding a query** — Room DAO is `app/.../data/FluidDao.kt`. Prefer `suspend fun … : List<T>` for one-shot reads and `Flow<List<T>>` for observable reads; the ViewModel turns flows into `StateFlow` via `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), …)`.
- **Backup format** — ZIP with entries under `db/` containing `fluid_track.db`, `fluid_track.db-shm`, `fluid_track.db-wal`. Restore validates each entry's canonical path against the dbDir (zip-slip guard) before writing. Don't bypass that check.

## Privacy posture (intentional, don't undo)

- `isMinifyEnabled = true` in app release strips `Log.v/d/i` via `-assumenosideeffects` in `proguard-rules.pro` so health data doesn't leak through logcat in release builds.
- `data_extraction_rules.xml` excludes the SQLite files from `<cloud-backup>` so Google Drive auto-backup doesn't ship the DB. `<device-transfer>` is kept open so a new phone setup can migrate data. `allowBackup="true"` is correct under these rules — don't flip it to false unless you also want to break device transfer.
- `PrintHelper` HTML-escapes all user-controlled fields and turns off `javaScriptEnabled` / `allowFileAccess` / `allowContentAccess` on the print WebView.

## Commit style

Lowercase imperative subject, no conventional-commit prefixes (`feat:`/`fix:` are not used in this repo). Bullets in the body when multiple things change.
