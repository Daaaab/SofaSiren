# Sofa Siren

## Product Overview & Core Flows

Dual-purpose alert app connecting two paired **Devices** (a **Pairing**, one **Peer** per **Device**). Use the terms in `GLOSSARY.md` in code, UI copy and docs. Decisions live in `docs/adr/`.

1. **Find My Phone**: a **Sender** sends a **Find Signal** to its **Peer**, the **Target**. On receipt, the Target's phone wakes up and starts an **Alert** (loud alarm stream audio overriding normal silent/media volume, blinking flashlight, continuous vibration) with an easy Stop action. Only the Target can stop it.
2. **Emergency Signal (SOS)**: a **Sender** triggers an **SOS Signal** from a quick-access entry point (e.g., Home Screen widget or Quick Settings tile). The Target starts an **Alert** (alarm audio, flashlight, vibration, plus optional location of the Sender).

### Signal, Backend & Tech Stack
- **Signal transport**: High-priority **FCM data-only push messages** (Firebase Spark free tier) — avoid Play-restricted SMS permissions (`RECEIVE_SMS`/`SEND_SMS`).
- **Backend**: **Cloudflare Workers (TypeScript)** + **Cloudflare D1 (SQLite)** on the free tier (never pauses on inactivity). Use native WebCrypto (`crypto.subtle`) for Firebase Service Account RS256 JWT signing (with OAuth2 token caching) to stay well within the 10 ms Free Tier CPU limit.
- **Security**: Only **Devices** in a **Pairing** (verified in D1) may send **Signals** to each other.
- **Android alert execution**: Use a Foreground Service (`AlertForegroundService`) triggered from `FirebaseMessagingService`, playing audio with `AudioAttributes.USAGE_ALARM`, blinking torch via `CameraManager.setTorchMode()`, and offering an immediate Stop notification/action.
- **SOS quick access (Android)**: Home Screen widget (Jetpack Glance) and/or Quick Settings `TileService` with accidental-tap protection (e.g., short countdown/confirm).

## Architecture (KMP + Compose Multiplatform UI)

This is a Kotlin Multiplatform (KMP) project sharing business logic, presentation state and UI in `:shared`. Screens are **Compose Multiplatform** composables in `shared/commonMain`. Each platform provides only a host (entry point, platform implementations, and navigation wiring):

- `shared/` (`commonMain`, `androidMain`, `commonTest`): Shared domain, data, and presentation (`ViewModel`, `UiState`, `UiEffect`).
- `androidApp/`: Android host: `Activity`, build variants, Android-only implementations, and Android navigation wiring. Screens come from `shared`.
- `iosApp/`: iOS host (deferred, see Current Scope). It can later host the same shared Compose UI.
- `worker/`: Cloudflare Workers (TypeScript) backend (`src/index.ts`, `wrangler.toml`, D1 SQLite migrations in `migrations/`). Not part of the Gradle build.

### Presentation Pattern: MVVM + Unidirectional Data Flow (UDF)

- **Shared `ViewModel` (`shared/commonMain`)**:
    - Uses `androidx.lifecycle.ViewModel`.
    - Exposes a **single immutable `StateFlow<UiState>`** per screen (no fragmented multiple `StateFlow`s) and a **single `Flow<UiEffect>`** (backed by a `Channel`) for one-off events (navigation, toasts/snackbars, alerts).
    - Exposes clear user-intent methods (e.g., `onRefresh()`) or a `sealed interface Action` + `onAction(Action)` for complex state machines.
    - Never holds platform UI references or navigation controllers.
- **Shared Compose UI (`shared/commonMain`)**:
    - **Screens**: Split each screen into a stateful `*Route` (collects state via `collectAsStateWithLifecycle()`, handles `effects` in `LaunchedEffect`, calls `ViewModel`) and a stateless `*Screen(state, callbacks)` composable for previews and UI tests.
    - **Hosts**: `androidApp` creates the `ViewModel`s and passes them to shared composables. `iosApp` (deferred) can do the same, or observe the shared `ViewModel` / `UiState` from SwiftUI.
    - **Navigation**: The navigation graph lives in `shared` and is hosted by each platform. Shared `ViewModel`s only emit navigation `UiEffect`s.

### Layers & Platform Abstractions

- **Package layout (feature-first)**: `com.jk.sofasiren.<feature>/{ui,domain,data}`, plus `core/` (shared infrastructure such as network and storage) and `di/` (Koin modules). Example: `pairing/ui`, `pairing/domain`, `pairing/data`.
    - Dependency rules: `domain` imports nothing from `ui`, `data` or Ktor. `ui` depends on `domain` only. `data` depends on `domain`. Only `di` sees everything.
    - Features do not import each other's `ui` or `data`. Share through `domain` interfaces or `core/`.
    - Backend DTOs and `WorkerApi` live in the feature's `data/network` (for example `pairing/data/network`), with DTOs grouped per backend route in `data/network/model/<route>/`.
    - DTOs stay `internal` in `data` and are mapped to `domain` entities. Add use cases only when they contain logic.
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
- **Template migration note**: `:shared` currently still contains the starter Compose Multiplatform `App.kt` template. For all new features, put screens in `:shared` as Compose Multiplatform UI, together with domain, data, and `ViewModel`s. Platform hosts only supply the entry point and platform implementations.

## Shared Tech Stack (`:shared`)

Libraries marked *planned* are not yet in `gradle/libs.versions.toml`. Add each one there with a pinned version when first used.

- **Networking**: Ktor Client (*planned*).
    - Put the shared client, routes, and request/response DTOs in `commonMain` (`data` layer).
    - Declare the engine per platform: the OkHttp engine goes in `androidMain` (`ktor-client-okhttp`).
    - The app does not talk to Firebase or Cloudflare secrets directly. All signal traffic goes through the Worker API.
    - Test repositories with Ktor `MockEngine` in `commonTest`.
- **Dependency injection**: Koin 4.2.2 (in `libs.versions.toml`). Shared modules: `commonMain/di` (`sharedModules`). Android platform bindings: `androidMain/di/AndroidPlatformModule.kt`. Koin starts in `androidApp` `SofaSirenApp`.
    - Koin modules for shared logic go in `commonMain`. The `ViewModel` bindings use `koin-compose-viewmodel` so they work in KMP.
    - Platform implementations (FCM, torch, location, DataStore file path, Ktor engine) are bound in Android modules (`androidMain` / `androidApp`), not in `commonMain`.
    - Start Koin from `androidApp` (`Application` class or `MainActivity`).
- **Key-value storage**: DataStore Preferences (`androidx.datastore:datastore-preferences-core`).
    - Use it for settings and the paired-device cache. Share the data layer code in `commonMain`, and pass in the file path from `androidMain`.
    - Store the device auth secret encrypted with an Android Keystore AES-GCM key, not as a plain preference.
    - Never store Firebase or Cloudflare secrets here.

## Android Tech Stack

Libraries marked *planned* are not yet in `gradle/libs.versions.toml`. Add each one there (pinned versions only, no inline versions in build files) when first used.

- **Firebase Cloud Messaging**: Firebase BoM + `firebase-messaging` (*planned*), with the `google-services` plugin. `google-services.json` stays out of git. No service account key goes in the app.
- **Navigation**: Navigation Compose with type-safe routes via `kotlinx.serialization` (*planned*). The navigation graph lives in `shared` (commonMain) and `androidApp` hosts it.
- **Foreground alert service (`AlertForegroundService`)**:
    - `NotificationCompat` on a high-importance channel. Use an alarm-category channel so the alert can bypass Do Not Disturb.
    - Declare a `foregroundServiceType` in the manifest (required on Android 14+).
    - High-priority FCM messages are the only reliable way to start the service from the background, so the Worker must send `android: { priority: "HIGH" }`.
    - Show a full-screen-intent notification. On Android 14+, `USE_FULL_SCREEN_INTENT` is not auto-granted to non-alarm/calling apps. Fall back to a normal notification and prompt the user to grant it.
- **Permissions**: `POST_NOTIFICATIONS` (API 33+). Request `ACCESS_FINE_LOCATION` only when the user enables location for SOS, never at launch.
- **Location (SOS, optional)**: `play-services-location` (`FusedLocationProviderClient`) (*planned*).
- **SOS quick access**:
    - Home Screen widget: Jetpack Glance (`glance-appwidget`) (*planned*).
    - Quick Settings: `TileService`.
    - Glance cannot run a live countdown. The widget opens a confirm screen or Activity that holds the countdown and the Cancel button.
- **Lint / formatting**: ktlint or detekt, run through Spotless (*planned*).

## Worker Tech Stack

Current: Wrangler 4, TypeScript 5.7, `@cloudflare/workers-types`, D1 binding `DB`, migrations in `worker/migrations/`. Routing is currently a hand-written `if` chain in `src/index.ts`. The items below are *planned*.

- **Router**: Hono, to replace the hand-written routing in `src/index.ts`.
- **Validation**: Zod on every request body and query parameter.
- **Auth**:
    - Store `devices.auth_secret_hash` as a SHA-256 hash. Never store the raw device secret.
    - Verify the bearer token on every request.
    - Check the **Pairing** in D1 before sending any **Signal**.
- **Pairing**:
    - Enforce `pairing_codes.expires_at`.
    - Make each code single-use.
    - Rate-limit the pair endpoint with the Workers Rate Limiting binding.
- **FCM send**:
    - Use the HTTP v1 endpoint `https://fcm.googleapis.com/v1/projects/{project_id}/messages:send`.
    - Sign the service account RS256 JWT with WebCrypto and cache the OAuth token (see Signal, Backend & Tech Stack above).
    - Send data-only payloads with `android.priority: "HIGH"` and a short TTL, so a stale alert doesn't fire hours later.
- **Secrets**: Set `FIREBASE_PRIVATE_KEY` (and the other Firebase values) with `wrangler secret put`. Local values go in `worker/.dev.vars`, which is gitignored.
- **Testing**: Vitest with `@cloudflare/vitest-pool-workers`, running inside workerd against local D1 (*planned*). Add an `npm test` script when adding it.
- **Lint**: ESLint or Biome (*optional*).

## Build & Test Policy (Do Not Run Builds/Tests Automatically)

- **Never run Gradle builds, Worker builds, or unit tests yourself** — do not spend tokens executing or polling builds/tests.
- After finishing code changes, state which verification command the user should run (so they can run it locally and paste any errors back):
    - Android build: `./gradlew :androidApp:assembleDebug`
    - Shared JVM unit tests: `./gradlew :shared:testAndroidHostTest`
    - Worker typecheck / local dev: `cd worker && npm run typecheck` / `npm run dev`

## Current Scope (Android Only)

- **Focus: Android only for now.** Build and change only `androidApp/`, the Android side of `shared/`, and `worker/`.
- **iOS is deferred.** Do not create, modify, or build `iosApp/` or `iosMain` code, and do not add iOS targets or iOS-only `expect`/`actual` implementations, unless the user explicitly asks for iOS work.
- The iOS targets and `iosMain` were removed from `:shared`. Re-add them when iOS work starts. Shared code in `commonMain` should stay platform-neutral so that is easy.
- The iOS references below describe the eventual target architecture, not current work.

## Guardrails (Never Do)

- **No SMS permissions**: Never add `RECEIVE_SMS`, `READ_SMS`, or `SEND_SMS` to `AndroidManifest.xml`.
- **No secrets in mobile code**: Never embed Firebase Service Account keys or Cloudflare secrets in `shared/`, `androidApp/`, or `iosApp/` (keep them strictly in Cloudflare Worker secrets).
- **SOS UX & copy safety**: Always guard quick-access SOS triggers against accidental pocket taps (e.g., short countdown with Cancel or hold gesture), and frame emergency copy as a supplemental personal alert tool—not a medical device or replacement for 112/911.