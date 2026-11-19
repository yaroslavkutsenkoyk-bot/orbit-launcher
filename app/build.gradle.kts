import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "dev.orbit.launcher"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.kutsenkoyaroslav2.orbit"
        minSdk = 31          // Android 12+: Material You colours, modern LauncherApps APIs
        targetSdk = 36       // runs fine on Android 17
        versionCode = 20
        versionName = "2.0"
    }

    // Optional local signing key (never committed): if keystore.properties exists, release builds
    // are signed with it so your own builds update each other. Without it (F-Droid, CI) the release
    // APK is left unsigned and the store signs it.
    val keyProps = rootProject.file("keystore.properties")
    if (keyProps.exists()) {
        val p = Properties().apply { keyProps.inputStream().use { load(it) } }
        signingConfigs {
            create("local") {
                storeFile = rootProject.file(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("local")
        }
    }

    // F-Droid and reproducible builds: don't embed Google's signed dependency list in the APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // If Robolectric's Android runtime jar has been placed here, use it instead of downloading.
            val jars = rootProject.file(".robolectric-jars")
            if (jars.isDirectory) {
                test.systemProperty("robolectric.offline", "true")
                test.systemProperty("robolectric.dependency.dir", jars.absolutePath)
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.07.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    // Material You colour maths (turns one colour into a full light/dark scheme). MIT licence.
    implementation("com.materialkolor:material-color-utilities:4.0.5")

    testImplementation("junit:junit:4.13.2")
    // Gesture tests run on the JVM with Robolectric (no phone needed): ./gradlew test
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
