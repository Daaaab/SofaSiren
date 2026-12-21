import org.gradle.internal.extensions.core.extra

// Dev environment: the local Worker started with `npm run dev`.
// 10.0.2.2 is the Android emulator's alias for the host machine.
// For a physical phone, use your laptop's LAN IP and run `npm run dev -- --ip 0.0.0.0`.
extra["workerBaseUrl"] = "http://10.0.2.2:8787"
