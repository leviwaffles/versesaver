import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp") // used by Room's annotation processor
}

android {
    namespace = "com.versesaver.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.versesaver.app"
        minSdk = 26 // adaptive launcher icon requires API 26+
        targetSdk = 34
        versionCode = 30
        versionName = "2.28"
    }

    // Signing: every app's key lives in ~/.android/keys/ on this PC. VerseSaver.properties there names
    // this app's keystore and passwords (pc-debug.keystore, which the phone's copy is signed with).
    // It replaces the default debug key, and release builds use it too, so either installs over the other.
    val appKey = File(System.getProperty("user.home"), ".android/keys/VerseSaver.properties")
    if (appKey.exists()) {
        val key = Properties().apply { appKey.inputStream().use { load(it) } }
        signingConfigs.getByName("debug") {
            storeFile = File(key.getProperty("storeFile"))
            storePassword = key.getProperty("storePassword")
            keyAlias = key.getProperty("keyAlias")
            keyPassword = key.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("debug") // this app's key, see above
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // -Pcards=<folder> writes the test cards there to look at.
        unitTests.all { t -> (project.findProperty("artLive") as String?)?.let { t.systemProperty("art.live", it) }; (project.findProperty("cards") as String?)?.let { t.systemProperty("cards.out", it) }; t.maxHeapSize = "2g"; t.jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED", "--add-opens=java.base/java.io=ALL-UNNAMED", "--add-opens=java.base/java.util=ALL-UNNAMED", "--add-opens=java.base/java.nio=ALL-UNNAMED", "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED"); t.testLogging.showStandardStreams = true }
    }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.navigation:navigation-compose:2.8.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // On-device OCR (bundled model, works offline) for camera scans and PDF import
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Room (local database)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.robolectric:robolectric:4.17") // draws share cards off-screen in tests
}
