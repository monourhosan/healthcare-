import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// With -Pscreens the tests also draw the app's pages into pictures on this computer, see app/src/screens.
val screens = providers.gradleProperty("screens").isPresent

android {
    namespace = "com.corewatch.companion"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.corewatch.companion"
        minSdk = 29
        targetSdk = 35
        versionCode = 23
        versionName = "2.3"
        // The watch maker's DFU key is not stored in the repo: put `dfu.key=<64 hex chars>` in local.properties.
        val props = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.reader()?.use { load(it) }
        }
        buildConfigField("String", "DFU_KEY", "\"${props.getProperty("dfu.key", "")}\"")
    }

    buildTypes {
        // The build for everyday use: optimised, and several times faster than the debug build. It is signed with this
        // computer's debug key, so it installs over a debug build (and back) without losing the app's data.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // A test copy that installs next to the real app ("Core Health Dev"), so trying something out touches neither the
        // user's data nor the watch link. How to fill it with a copy of the data: docs/TECHNICAL_NOTES.md.
        create("dev") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".dev"
            matchingFallbacks += "debug"
            // -PminDev: the test copy goes through the minifier like the real app, to find out what that breaks.
            if (providers.gradleProperty("minDev").isPresent) {
                isDebuggable = false
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        // The test classes don't depend on each other, so two run at a time.
        unitTests.all { it.maxParallelForks = 2; if (screens) it.maxHeapSize = "2g" }
        unitTests.isIncludeAndroidResources = screens
    }
    if (screens) sourceSets.getByName("test").java.srcDir("src/screens/java")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Health Connect (the data store Google's health apps read from)
    implementation("androidx.health.connect:connect-client:1.1.0-rc01")

    testImplementation("junit:junit:4.13.2")
    if (screens) testImplementation("org.robolectric:robolectric:4.14.1")
}
