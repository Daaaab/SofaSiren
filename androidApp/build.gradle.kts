import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.googleServices)
}

// Each environment's Worker URL lives in config/<name>.properties.
// production.properties is gitignored: copy production.properties.example and fill it in.
// Returns null when the file is missing or still holds the REPLACE placeholder,
// so only prod tasks fail on a fresh clone (see the check below).
fun workerBaseUrl(environment: String): String? {
    val file = file("config/$environment.properties")
    if (!file.exists()) return null
    val properties = Properties().apply { file.inputStream().use(::load) }
    val url = checkNotNull(properties.getProperty("workerBaseUrl")) { "Missing workerBaseUrl in ${file.name}" }
    return url.takeUnless { it.contains("REPLACE") }
}

val devWorkerUrl = checkNotNull(workerBaseUrl("dev")) { "Missing or unset workerBaseUrl in androidApp/config/dev.properties" }
val localWorkerUrl = checkNotNull(workerBaseUrl("local-worker")) { "Missing or unset workerBaseUrl in androidApp/config/local-worker.properties" }
val prodWorkerUrl = workerBaseUrl("production")

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_11
    }
}
dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodelCompose)
    implementation(libs.koin.android)
    implementation(libs.koin.compose.viewmodel)

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.timber)
}

android {
    namespace = "com.jk.sofasiren"
    compileSdk {
        version = release(libs.versions.android.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.jk.sofasiren"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }

    flavorDimensions += "environment"
    productFlavors {
        create("dev") {
            dimension = "environment"
            // Separate app id so dev and production can be installed side by side.
            applicationIdSuffix = ".dev"
            buildConfigField("String", "WORKER_BASE_URL", "\"$devWorkerUrl\"")
        }
        create("local") {
            dimension = "environment"
            // Same app id and Firebase app as dev (src/local/google-services.json is a copy of src/dev's).
            // Installing this flavor replaces the dev build on a phone.
            applicationIdSuffix = ".dev"
            buildConfigField("String", "WORKER_BASE_URL", "\"$localWorkerUrl\"")
        }
        create("prod") {
            dimension = "environment"
            // Placeholder when production.properties is missing; the check at the bottom stops prod builds in that case.
            buildConfigField("String", "WORKER_BASE_URL", "\"${prodWorkerUrl ?: ""}\"")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// A fresh clone has no production.properties. Dev and shared tasks still work; prod builds stop here.
tasks.matching { it.name.startsWith("generateProd") && it.name.endsWith("BuildConfig") }.configureEach {
    doFirst {
        check(prodWorkerUrl != null) {
            "Missing or unset workerBaseUrl in androidApp/config/production.properties. Copy production.properties.example and fill in the values."
        }
    }
}
