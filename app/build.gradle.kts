plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.vigor"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.vigor"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
        // GitHub repository ("owner/name") whose releases deliver app updates; empty turns the updater off.
        // Phones only; for an emulator build with -Pvigor.abi=x86_64
        ndk { abiFilters += providers.gradleProperty("vigor.abi").getOrElse("arm64-v8a") }
        buildConfigField("String", "UPDATE_REPO", "\"${providers.gradleProperty("vigor.updateRepo").getOrElse("")}\"")
    }

    buildTypes {
        release {
            // R8 drops the unused parts of the Claude SDK: ~100 MB -> a few MB
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Same key as debug builds made on this PC, so installed copies accept updates.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/*.kotlin_module", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*",
                "META-INF/versions/**", "META-INF/native-image/**", "META-INF/INDEX.LIST", "META-INF/*.version", "META-INF/FastDoubleParser-*"
            )
        }
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.3")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("com.google.guava:guava:33.3.1-android") // ListenableFuture for CameraX (Health Connect pulls in an empty stub)
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Camera rep counter (pose estimation runs on the phone, nothing is uploaded)
    val camerax = "1.4.1"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")

    // Optional AI coach and food-photo analysis with the user's own Claude API key
    implementation("com.anthropic:anthropic-java:3.16.0")

    testImplementation("junit:junit:4.13.2")
}
