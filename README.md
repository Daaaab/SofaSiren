# Sofa Siren

This project is for those who often ask their relatives "Have you seen my phone ?". 
It allows user to send notification signal to the lost phone to trigger the alarm. 
Secondary usecase is sending SOS signal to paired phone.

Information flow:

Phone A ---> Cloudflare (workers) ---> Firebase (FCM) ---> Phone B

-------------------------------------------------------

Sofa Siren is a Kotlin Multiplatform application targeting Android and iOS.

This repository contains:
- **Android app** – the Android application.
- **iOS app** – the iOS application.
- **Shared code** – functionality shared between Android and iOS.
- **Backend** – a Cloudflare Worker responsible for server-side functionality.

---

# 🚀 Getting Started

This guide will help you set up the project and run the Android application locally.

You only need to complete the initial setup once. After that, starting the app is straightforward.

## 1. What you need

Before getting started, install the following:

| Software | Purpose |
|---|---|
| Android Studio | Build and run the Android app |
| Node.js (LTS) + npm | Run the backend |
| Cloudflare account (free) | Host and manage the backend database |
| Git | Clone the repository |

**Important:** Android Studio includes its own JDK, so you don't need to install Java separately.

You also need an Android emulator or a physical Android device.

## 2. Initial setup

There are two components that need to be configured before running the application:

1. Backend (Cloudflare Worker).
2. Android application.

### Step 2.1 – Set up the backend

The backend runs locally on your computer during development.

Open a terminal and execute:

```bash
cd worker
npm install
cp wrangler.example.toml wrangler.toml
```

Next, configure your Cloudflare credentials:

1. Create a free account at Cloudflare.
2. Run the following command and follow the authentication instructions:

```bash
npx wrangler login
```

3. Create the local development database:

```bash
npx wrangler d1 create sofa-siren-db
```

4. Open `worker/wrangler.toml` and replace the placeholders:

- `database_id` – paste the ID returned by the previous command.
- Each `namespace_id` – use a different number for each namespace. They only need to be unique within your Cloudflare account.

Now initialize the database:

```bash
npm run db:migrate:local
```

Your backend is ready!

### Step 2.2 – Configure the Android application

The project uses three Android configurations (called *build variants*).

You don't need to understand the technical differences right now. Just know that:

| Configuration | Description |
|---|---|
| `dev` | Connects to your locally running backend. |
| `local` | Also connects to your locally running backend, but uses a separate configuration file. |
| `prod` | Connects to the deployed production backend. |

For local development, we'll use **dev**.

First, create the production configuration file:

```bash
cp androidApp/config/production.properties.example androidApp/config/production.properties
```

Open `androidApp/config/production.properties` and replace the placeholder URL with your deployed Worker's URL.

This file is required by the build, even if you're only running the development version.

### Step 2.3 – Configure Firebase (dev and local)

The `dev` and `local` configurations require a Firebase configuration file.

To obtain it:

1. Open the Firebase Console.
2. Select your Firebase project.
3. Register or select your Android application.
4. Download `google-services.json`.

Place the downloaded file in:

```text
androidApp/src/dev/google-services.json
```

Then make a copy for the local configuration:

```bash
cp androidApp/src/dev/google-services.json androidApp/src/local/google-services.json
```

**Important:** These files contain project configuration and are excluded from Git. Never commit them.

The production configuration does not currently use this file.

---

# ▶️ Running the Application

Once the initial setup is complete, you're ready to run Sofa Siren.

## 3. Start the backend

Every time you want to run the application against your local backend, start the Worker.

Open a terminal:

```bash
cd worker
npm run dev
```

The backend should now be available at:

```text
http://localhost:8787
```

You can check whether it's running by opening the following address in your browser:

```text
http://localhost:8787/health
```

Keep this terminal window open while using the application.

## 4. Run the Android application

1. Open the project in Android Studio.
2. Wait for Gradle synchronization to finish.
3. Open the **Build Variants** panel.
4. Select `devDebug` for the `androidApp` module.
5. Start your Android emulator.
6. Click **Run ▶** in Android Studio.

Your application should now start.

### Important: Connect the emulator to your backend

The Android emulator needs a connection to the backend running on your computer.

After starting the emulator, open a terminal and execute:

```bash
adb reverse tcp:8787 tcp:8787
```

This command forwards requests from the emulator to your computer.

**You must execute this command every time you restart the emulator.**

Without it, the application won't be able to communicate with your local backend.

### Alternative: Run using the terminal

You can also install the application directly using Gradle:

For `dev`:

```bash
./gradlew :androidApp:installDevDebug
```

For `local`:

```bash
./gradlew :androidApp:installLocalDebug
```

---

# 📱 Using a Physical Android Device

You can also run the application on your physical phone.

In this case, the phone and your computer must be connected to the same Wi-Fi network.

Follow these steps:

1. Find your computer's local network IP address (LAN IP).
2. Start the backend with network access enabled:

```bash
cd worker
npm run dev -- --ip 0.0.0.0
```

3. Open `androidApp/config/dev.properties`.
4. Update `workerBaseUrl` to use your computer's IP address:

```properties
workerBaseUrl=http://YOUR-LAN-IP:8787
```

For example:

```properties
workerBaseUrl=http://192.168.1.100:8787
```

5. Rebuild and run the Android application.

If you're using the `local` configuration, update `androidApp/config/local-worker.properties` instead.

---

# ⚙️ Understanding the Build Configurations

The project has three Android product flavors.

| Flavor | Backend | Application ID | Intended use |
|---|---|---|---|
| `dev` | Local Worker | `com.jk.sofasiren.dev` | Local development |
| `local` | Local Worker | `com.jk.sofasiren.dev` | Alternative local configuration |
| `prod` | Deployed Worker | `com.jk.sofasiren` | Production |

A few things worth knowing:

- `dev` and `local` share the same application ID and Firebase application. Installing one replaces the other.
- `prod` has a separate application ID, so it can be installed alongside the development version.
- `dev` uses `androidApp/config/dev.properties`.
- `local` uses `androidApp/config/local-worker.properties`.
- `prod` uses `androidApp/config/production.properties`.

The production configuration always connects to the deployed backend. You don't need to start your local Worker when running it.

### Available build commands

| Build | Command |
|---|---|
| Android Dev | `./gradlew :androidApp:assembleDevDebug` |
| Android Local | `./gradlew :androidApp:assembleLocalDebug` |
| Android Production | `./gradlew :androidApp:assembleProdRelease` |

---

# 🔍 Troubleshooting

## The application cannot connect to the backend

**Symptom:** The application fails to communicate with the server.

Check the following:

1. Is the backend running?
2. Did you execute `adb reverse tcp:8787 tcp:8787` after starting the emulator?
3. Is the correct backend URL configured in your properties file?

### Common connection errors

| Error | Possible cause | Solution |
|---|---|---|
| `ConnectException: Failed to connect to /127.0.0.1:8787` | Backend isn't
