import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "dev.android.anotheriptvplayer"
    compileSdk = 36

    defaultConfig {
        applicationId = "uk.co.dbak91.anotheriptvplayer"
        // 22 = Fire OS 5 (Fire TV Stick 2nd gen). libmpv is built for API 21.
        minSdk = 22
        targetSdk = 36
        versionCode = 5
        versionName = "1.3.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // One APK for phones and Fire TV (the user picks a mode at first
        // launch). Fire sticks often run a 32-bit userspace, so armeabi-v7a
        // stays in. media-kit ships only these ABIs and the CMake JNI bridge
        // links `jniLibs/<abi>/libmpv.so`: never add an ABI without staging
        // an .so first.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17"
            }
        }
    }

    externalNativeBuild {
        cmake {
            // CMake 3.22+ ships with the NDK side-by-side bundle on AGP 8;
            // pinning keeps reproducible JNI builds across machines.
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    signingConfigs {
        val dbakKsFile = rootProject.file("../../release-signing/anotheriptvplayer-release.p12")
        val dbakPass = System.getenv("ANOTHERIPTVPLAYER_SIGNING_PASSWORD")
        if (dbakKsFile.exists() && !dbakPass.isNullOrBlank()) {
            create("release") {
                storeFile = dbakKsFile
                storeType = "PKCS12"
                storePassword = dbakPass
                keyAlias = "anotheriptvplayer-release"
                keyPassword = dbakPass
            }
        } else if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        // java.time (EPG, dates) needs API 26; desugar it for Fire OS 5/6.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        // Enables BuildConfig.VERSION_NAME used by the settings "About" row.
        buildConfig = true
    }

    // Room schemas are exported so future migrations can diff against them.
    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // Room — SQLite persistence (Android counterpart of GRDB on iOS).
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Networking + JSON for the Xtream API (Android counterparts of URLSession +
    // JSONDecoder used by iOS `XtreamAPIClient`).
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.kotlinx.serialization.json)

    // Coil — image loading for the dashboard's category shelves
    // (Android counterpart of iOS `CachedImage`).
    implementation(libs.coil.compose)

    // WorkManager — long-running background downloads with a foreground
    // service. iOS uses `URLSessionConfiguration.background(withIdentifier:)`;
    // on Android the system-blessed equivalent is `CoroutineWorker`-as-
    // foreground-service so the OS doesn't reap a half-finished download.
    implementation(libs.androidx.work.runtime.ktx)

    // DocumentFile — wrapper around SAF tree URIs. The user picks an `.m3u`
    // file via `ACTION_OPEN_DOCUMENT`; DocumentFile gives us a stable handle
    // to read the bytes back without having to keep the original Uri around.
    implementation(libs.androidx.documentfile)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
