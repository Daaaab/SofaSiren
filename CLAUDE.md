# Sofa Siren

## Product Overview & Core Flows

Dual-purpose alert app connecting trusted devices (Actor A ↔ Actor B):

1. **Find My Phone**: Actor B sends a find signal to Actor A's lost phone. On receipt, A's phone wakes up and starts a foreground alert (loud alarm stream audio overriding normal silent/media volume, blinking flashlight, continuous vibration) with an easy Stop action.
2. **Emergency Signal (SOS)**: Actor A triggers an SOS from a quick-access entry point (e.g., Home Screen widget or Quick Settings tile). Actor B's phone receives the signal and starts a foreground alert (alarm audio, flashlight, vibration, plus optional location).

### Signal, Backend & Tech Stack
- **Signal transport**: High-priority **FCM data-only push messages** (Firebase Spark free tier) — avoid Play-restricted SMS permissions (`RECEIVE_SMS`/`SEND_SMS`).
- **Backend**: **Cloudflare Workers (TypeScript)** + **Cloudflare D1 (SQLite)** on the free tier (never pauses on inactivity). Use native WebCrypto (`crypto.subtle`) for Firebase Service Account RS256 JWT signing (with OAuth2 token caching) to stay well within the 10 ms Free Tier CPU limit.
- **Security**: Only explicitly paired/trusted devices (verified in D1) may trigger alerts on each other.
- **Android alert execution**: Use a Foreground Service (`AlertForegroundService`) triggered from `FirebaseMessagingService`, playing audio with `AudioAttributes.USAGE_ALARM`, blinking torch via `CameraManager.setTorchMode()`, and offering an immediate Stop notification/action.
- **SOS quick access (Android)**: Home Screen widget (Jetpack Glance) and/or Quick Settings `TileService` with accidental-tap protection (e.g., short countdown/confirm).

## Architecture (KMP + Native UI)

This is a Kotlin Multiplatform (KMP) project sharing business logic and presentation state in `:shared`, while keeping **native UI layers** on each platform:

- `shared/` (`commonMain`, `androidMain`, `iosMain`, `commonTest`): Shared domain, data, and presentation (`ViewModel`, `UiState`, `UiEffect`).
- `androidApp/`: Native Android UI using Jetpack Compose and Android navigation.
- `iosApp/`: Native iOS UI using SwiftUI and native iOS navigation.
- `worker/`: Cloudflare Workers (TypeScript) backend (`src/index.ts`, `wrangler.toml`, D1 SQLite migrations in `migrations/`). Not part of the Gradle build.

### Presentation Pattern: MVVM + Unidirectional Data Flow (UDF)

- **Shared `ViewModel` (`shared/commonMain`)**:
    - Uses `androidx.lifecycle.ViewModel`.
    - Exposes a **single immutable `StateFlow<UiState>`** per screen (no fragmented multiple `StateFlow`s) and a **single `Flow<UiEffect>`** (backed by a `Channel`) for one-off events (navigation, toasts/snackbars, alerts).
    - Exposes clear user-intent methods (e.g., `onRefresh()`) or a `sealed interface Action` + `onAction(Action)` for complex state machines.
    - Never holds platform UI references or navigation controllers.
- **Native UI (`androidApp` / `iosApp`)**:
    - **Android (Compose)**: Split each screen into a stateful `*Route` (collects state via `collectAsStateWithLifecycle()`, handles `effects` in `LaunchedEffect`, calls `ViewModel`) and a stateless `*Screen(state, callbacks)` composable for previews and UI tests.
    - **iOS (SwiftUI)**: Observe the same shared `ViewModel` / `UiState` and trigger navigation/alerts from `UiEffect`s.
    - **Navigation**: Stays native on each platform; shared `ViewModel`s only emit navigation `UiEffect`s.

### Layers & Platform Abstractions

- **Layers in `commonMain`** (organized by feature + `core/`):
    - `ui` / `presentation`: `ViewModel`, `UiState`, `UiEffect`
    - `domain`: pure Kotlin models, repository interfaces, optional `UseCase`s
    - `data`: repository implementations (Single Source of Truth), remote/local data sources, DTOs/mappers
- **Platform-specific code**:
    - Prefer **interfaces in `commonMain`** with platform implementations injected via DI (or passed from Swift/Android) for services requiring `Context`, Swift/iOS SDKs, or test fakes.
    - Reserve **`expect` / `actual`** for small, stateless helpers without external dependencies.
- **Testing**: Keep `ViewModel`, use-case, and repository unit tests in `shared/src/commonTest` using fakes.

## Project Identity & Toolchain

- **Packages & IDs**:
    - Android `namespace` / `applicationId`: `com.jk.sofasiren`
    - `:shared` `namespace`: `com.jk.sofasiren.shared`
    - Gradle `rootProject.name`: `SofaSiren`
- **Toolchain**: Kotlin `2.5.0`, AGP `9.3.1` (`com.android.kotlin.multiplatform.library` in `:shared`), Android `minSdk 28`, `compileSdk 37` (`minorApiLevel 1`), `targetSdk 37`, JVM target `11`.
- **Template migration note**: `:shared` currently still contains the starter Compose Multiplatform `App.kt` template. For all new features, keep UI native in `androidApp` / `iosApp` and only place domain, data, and `ViewModel`s in `:shared`.

## Build & Test Policy (Do Not Run Builds/Tests Automatically)

- **Never run Gradle builds, Worker builds, or unit tests yourself** — do not spend tokens executing or polling builds/tests.
- After finishing code changes, state which verification command the user should run (so they can run it locally and paste any errors back):
    - Android build: `./gradlew :androidApp:assembleDebug`
    - Shared JVM unit tests: `./gradlew :shared:testAndroidHostTest`
    - iOS simulator tests (macOS/Xcode only): `./gradlew :shared:iosSimulatorArm64Test`
    - Worker typecheck / local dev: `cd worker && npm run typecheck` / `npm run dev`

## Current Scope (Android Only)

- **Focus: Android only for now.** Build and change only `androidApp/`, the Android side of `shared/`, and `worker/`.
- **iOS is deferred.** Do not create, modify, or build `iosApp/` or `iosMain` code, and do not add iOS targets or iOS-only `expect`/`actual` implementations, unless the user explicitly asks for iOS work.
- Shared code in `commonMain` should stay platform-neutral so iOS can be picked up later without rework, but do not add iOS wiring now.
- The iOS references below describe the eventual target architecture, not current work.

## Guardrails (Never Do)

- **No SMS permissions**: Never add `RECEIVE_SMS`, `READ_SMS`, or `SEND_SMS` to `AndroidManifest.xml`.
- **No secrets in mobile code**: Never embed Firebase Service Account keys or Cloudflare secrets in `shared/`, `androidApp/`, or `iosApp/` (keep them strictly in Cloudflare Worker secrets).
- **SOS UX & copy safety**: Always guard quick-access SOS triggers against accidental pocket taps (e.g., short countdown with Cancel or hold gesture), and frame emergency copy as a supplemental personal alert tool—not a medical device or replacement for 112/911.