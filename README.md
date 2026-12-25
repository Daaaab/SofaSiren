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

### 2. Configure the Android app

The Android app has two product flavors, and each one sets the Worker URL:

- `dev`: the local Worker at `http://10.0.2.2:8787`. `10.0.2.2` is the emulator's alias for your computer. It installs as `com.jk.sofasiren.dev`, so it can sit beside the production app.
- `prod`: the deployed Worker.

The URLs are in `androidApp/config/`. `dev.properties` is committed. `production.properties` is gitignored, and the build fails without it, so create it once:

```bash
cp androidApp/config/production.properties.example androidApp/config/production.properties
```

Then replace the placeholder URL inside it with your Worker's URL.

`google-services.json` is not needed yet. It's required once Firebase messaging is added.

### 3. Run the dev variant against your local Worker

1. Keep the backend running: `cd worker` and `npm run dev`, as in step 1.
2. In Android Studio, open the **Build Variants** panel and select `devDebug`. Then run `androidApp` on an emulator.
   Or from the terminal: `./gradlew :androidApp:installDevDebug`.
   - On the emulator, run `adb reverse tcp:8787 tcp:8787` after each emulator start. `dev.properties` uses `127.0.0.1`, which the device reaches through this tunnel. The emulator's `10.0.2.2` route timed out for the app on our test machine.
3. To use a physical phone, the phone and your computer must be on the same Wi-Fi network:
   - Find your computer's LAN IP address.
   - Restart the Worker with `npm run dev -- --ip 0.0.0.0`.
   - In `androidApp/config/dev.properties`, set `workerBaseUrl` to `http://<LAN-IP>:8787`.
   - Rebuild the app.

The production build is `prodDebug` or `prodRelease`. It always uses the deployed Worker, so the local server isn't involved.

### Running the apps

Use the run configurations provided by the run widget in your IDE's toolbar. You can also use these commands and options:

- Android dev app: `./gradlew :androidApp:assembleDevDebug`
- Android production app: `./gradlew :androidApp:assembleProdRelease`
- iOS app: open the [/iosApp](./iosApp) directory in Xcode and run it from there.

### Debugging the dev app

Debug builds log every HTTP request and response to logcat under the tag `Ktor`, with request and response bodies. Device secrets and bearer tokens are replaced with `<redacted>`. Release builds don't log anything.

1. Start the Worker: `cd worker` and `npm run dev`. Each request also appears in this terminal with its status code.
2. On the emulator, forward the Worker to the device. Run this after every emulator start and every adb restart, because the forwarding is not kept:

   ```bash
   adb reverse tcp:8787 tcp:8787
   ```

3. Run `devDebug` from Android Studio, or run `./gradlew :androidApp:installDevDebug`.
4. Watch the logs in a terminal:

   ```bash
   adb logcat -s Ktor
   ```

   In Android Studio, filter the Logcat window by the tag `Ktor`.

If a request fails, the logs show the exception:

- `ConnectException: Failed to connect to /127.0.0.1:8787`: the Worker isn't running, or the `adb reverse` step is missing.
- `Connect timeout has expired` on `10.0.2.2`: the app's route to `10.0.2.2` is broken on some emulators. `dev.properties` uses `127.0.0.1` through the `adb reverse` tunnel to avoid it.

### Running tests

Use the run button in your IDE's editor gutter, or run tests using Gradle tasks:

- Android tests: `./gradlew :shared:testAndroidHostTest`
- iOS tests: `./gradlew :shared:iosSimulatorArm64Test`

---

Learn more about [Kotlin Multiplatform](https://www.jetbrains.com/help/kotlin-multiplatform-dev/get-started.html)…
