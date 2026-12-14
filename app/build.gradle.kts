plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.youssef.sukun"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.youssef.sukun"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 53
        versionName = "1.23.0"
        vectorDrawables {
            useSupportLibrary = true
        }
        // Arabic-only UI: strip other locales' string resources from libraries
        // Arabic + English UI: values-en must NOT be stripped from the APK.
        resConfigs("ar", "en")
        // Tecno Spark 40 Pro is arm64. ML Kit translate ships a ~16 MB native
        // lib per ABI (4 ABIs = ~62 MB uncompressed in the APK) — keep only
        // arm64 to drop the other three ABIs (~46 MB). No other dependency
        // bundles native libs, so this is a no-op for them.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // The resolver's address comes from a repository secret at build time, never from the
    // source. When the secret is absent the field is empty and the resolver is disabled, so
    // a missing secret can never break a release.
    val resolverBaseUrl = (System.getenv("RESOLVER_BASE_URL") ?: "").trim()
    defaultConfig {
        buildConfigField(
            "String",
            "RESOLVER_BASE_URL",
            "\"" + resolverBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        )
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getenv("KEYSTORE_PATH") ?: "sukun-release.keystore")
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            isMinifyEnabled = false
        }
        release {
            // Fixed keystore in CI (env vars from GitHub secrets SUKUN_*).
            // Local builds without those env vars fall back to the debug key
            // so they keep working; CI always sets the env vars.
            signingConfig = if (System.getenv("KEYSTORE_PATH") != null && System.getenv("KEYSTORE_PASSWORD") != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    kotlin {
        jvmToolchain(17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

dependencies {
    // Core Android
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.material3)
    implementation(libs.material.icons.extended)

    // Room
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    // WorkManager
    implementation(libs.work.runtime.ktx)

    // Coil 3
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    // OkHttp
    implementation(libs.okhttp)
    debugImplementation(libs.okhttp.logging)

    // Coroutines
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)

    // Serialization
    implementation(libs.kotlinx.serialization.json)

    // ML Kit on-device translation (English -> Arabic, no API key)
    implementation("com.google.mlkit:translate:17.0.3")

    // Navigation
    implementation(libs.navigation.compose)

    // Media3 (ExoPlayer): native trailer playback — WebView's video
    // pipeline renders black frames (audio only) on MediaTek devices
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.ui)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.jsoup)

    // Desugar
    coreLibraryDesugaring(libs.core.library.desugaring)

    // Tests that must pass before a release: the filters and the films load, no network.
    testImplementation("junit:junit:4.13.2")
    // The real org.json, so the snapshot parser can be tested off the device.
    testImplementation("org.json:json:20240303")
}