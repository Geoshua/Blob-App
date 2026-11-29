plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.geoshua.childsafety"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.geoshua.childsafety"
        minSdk = 30
        targetSdk = 35
        versionCode = 5
        versionName = "0.2.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { buildConfig = true }

    defaultConfig {
        // ONNX Runtime (stage model) ships about 15 to 20 MB of native code per ABI: phones and the emulator only.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    androidResources {
        // The models are copied out of the APK once; compressing it only costs build and start time.
        noCompress += listOf("onnx", "bin")
    }

    defaultConfig {
        // Help platform base URL for the hand-off (SPEC-app.md 3.7). Empty until the site is hosted:
        // the hand-off then opens the bundled offline guide.
        buildConfigField("String", "HELP_BASE_URL", "\"\"")
    }

    // demo: shows and exports captured text, for development and the stage.
    // pilot: never shows, logs or exports message content (SPEC-app.md, section 5).
    flavorDimensions += "mode"
    productFlavors {
        create("demo") {
            dimension = "mode"
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            buildConfigField("boolean", "SHOW_CONTENT", "true")
            // Demo: check-in caps off (SPEC-app.md 5), so the blob can be shown again and again.
            buildConfigField("boolean", "RISK_CAPS", "false")
            // Demo: the report and saved-chat screens can be screenshotted and recorded, for presentations.
            buildConfigField("boolean", "SCREEN_PROTECTION", "false")
        }
        create("pilot") {
            dimension = "mode"
            buildConfigField("boolean", "SHOW_CONTENT", "false")
            buildConfigField("boolean", "RISK_CAPS", "true")
            // Pilot: those screens are kept out of screenshots, recordings and the recent-apps picture.
            buildConfigField("boolean", "SCREEN_PROTECTION", "true")
        }
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    lint {
        abortOnError = true
        // The child-facing check-in strings exist in English and German; the debug screen is English only.
        disable += "MissingTranslation"
    }

    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/detectorAssets"))
    // The on-device model check reads the same vectors as the unit tests.
    sourceSets["androidTest"].assets.srcDir("src/test/resources")
}

// The cue lists and thresholds have one source, ../text-model. The build copies them into the APK.
val copyDetectorAssets = tasks.register<Copy>("copyDetectorAssets") {
    from(rootProject.file("../text-model")) { include("cues.json", "thresholds.json", "fusion.json", "category.json") }
    into(layout.buildDirectory.dir("generated/detectorAssets/detector"))
}
tasks.named("preBuild") { dependsOn(copyDetectorAssets) }

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    // First10's stage model (int8 ONNX), a second opinion next to the cue rules (SPEC-v2.1.md 1).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")
    testImplementation("junit:junit:4.13.2")
    // android.jar only has stubs of org.json; unit tests need the real one.
    testImplementation("org.json:json:20240303")
    // On-device check of the bundled models (app/src/androidTest); run by hand, see android/README.md.
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
