plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.geoshua.childsafety"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.geoshua.childsafety"
        minSdk = 29
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
    }

    buildFeatures { buildConfig = true }

    // demo: shows and exports captured text, for development and the stage.
    // pilot: never shows, logs or exports message content (SPEC-app.md, section 5).
    flavorDimensions += "mode"
    productFlavors {
        create("demo") {
            dimension = "mode"
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            buildConfigField("boolean", "SHOW_CONTENT", "true")
        }
        create("pilot") {
            dimension = "mode"
            buildConfigField("boolean", "SHOW_CONTENT", "false")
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

    lint { abortOnError = true }

    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/detectorAssets"))
}

// The cue lists and thresholds have one source, ../text-model. The build copies them into the APK.
val copyDetectorAssets = tasks.register<Copy>("copyDetectorAssets") {
    from(rootProject.file("../text-model")) { include("cues.json", "thresholds.json") }
    into(layout.buildDirectory.dir("generated/detectorAssets/detector"))
}
tasks.named("preBuild") { dependsOn(copyDetectorAssets) }

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    testImplementation("junit:junit:4.13.2")
    // android.jar only has stubs of org.json; unit tests need the real one.
    testImplementation("org.json:json:20240303")
}
