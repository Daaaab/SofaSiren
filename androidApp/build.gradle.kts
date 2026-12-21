import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

// Each environment's Worker URL lives in config/<name>.gradle.kts.
// production.gradle.kts is gitignored: copy production.gradle.kts.example and fill it in.
fun workerBaseUrl(environment: String): String {
    val script = file("config/$environment.gradle.kts")
    check(script.exists()) {
        "Missing ${script.relativeTo(rootDir)}. Copy the matching .example file and fill in the values."
    }
    project.apply(from = script)
    val url = project.extra["workerBaseUrl"] as String
    check(!url.contains("REPLACE")) { "Set a real workerBaseUrl in ${script.name}" }
    return url
}

val devWorkerUrl = workerBaseUrl("dev")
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

    implementation(libs.compose.uiToolingPreview)
    debugImplementation(libs.compose.uiTooling)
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
        create("prod") {
            dimension = "environment"
            buildConfigField("String", "WORKER_BASE_URL", "\"$prodWorkerUrl\"")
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
