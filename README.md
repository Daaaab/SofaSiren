This is a Kotlin Multiplatform project targeting Android, iOS.

* [/iosApp](./iosApp/iosApp) contains an iOS application. Even if you’re sharing your UI with Compose Multiplatform,
  you need this entry point for your iOS app. This is also where you should add SwiftUI code for your project.

* [/shared](./shared/src) is for code that will be shared across your Compose Multiplatform applications.
  It contains several subfolders:
  - [commonMain](./shared/src/commonMain/kotlin) is for code that’s common for all targets.
  - Other folders are for Kotlin code that will be compiled for only the platform indicated in the folder name.
    For example, if you want to use Apple’s CoreCrypto for the iOS part of your Kotlin app,
    the [iosMain](./shared/src/iosMain/kotlin) folder would be the right place for such calls.
    Similarly, if you want to edit the Desktop (JVM) specific part, the [jvmMain](./shared/src/jvmMain/kotlin)
    folder is the appropriate location.

## Getting started (first run)

### Prerequisites

- Android Studio, with the JDK it bundles.
- Node.js LTS with npm, for the backend in [/worker](./worker).
- A free Cloudflare account, and `npx wrangler login` run once. Creating the D1 database needs it, even for local development.

### 1. Run the backend locally

```bash
cd worker
npm install
cp wrangler.example.toml wrangler.toml
```

Edit `worker/wrangler.toml` and replace the `REPLACE_WITH_*` placeholders:

- `database_id`: create the database with `npx wrangler d1 create sofa-siren-db` and copy the ID it prints.
- Each `namespace_id`: any two different numbers. They only need to be unique within your Cloudflare account.

Then apply the migrations and start the server:

```bash
npm run db:migrate:local
npm run dev
```

The server runs on `http://localhost:8787`. Check it with:

```bash
curl -s localhost:8787/health
```

The full pairing walkthrough is in [worker/README.md](./worker/README.md). `.dev.vars` (Firebase values) is not needed until push notifications are added.

### 2. Open the Android app

1. Open the project root in Android Studio and wait for Gradle sync to finish.
2. Run the `androidApp` configuration from the run widget, or run `./gradlew :androidApp:assembleDebug`.

`google-services.json` is not needed yet. It's required once Firebase messaging is added.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android app: `./gradlew :androidApp:assembleDebug`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- iOS tests: `./gradlew :shared:iosSimulatorArm64Test`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…
