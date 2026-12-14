plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Version comes from the git tag in CI (v1.2.3 -> 1.2.3); local/dev builds are 0.0.1.
val appVersion: String = (System.getenv("APP_VERSION") ?: "0.0.1").removePrefix("v")
val (vMajor, vMinor, vPatch) = appVersion.split(".").map { it.toIntOrNull() ?: 0 }.let {
    Triple(it.getOrElse(0) { 0 }, it.getOrElse(1) { 0 }, it.getOrElse(2) { 0 })
}
// CI sets APP_VERSION_CODE (minutes since 2025-01-01, see .github/scripts/version-code.sh)
// so every CI build, from a merge to main or a tag, installs over the one before it.
val appVersionCode: Int? = System.getenv("APP_VERSION_CODE")?.toIntOrNull()
val dataDir = rootDir.parentFile.resolve("data")

android {
    namespace = "io.github.ahmedkirak.rasayel"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.rasayel" // final: never change after the first release
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode ?: (vMajor * 10000 + vMinor * 100 + vPatch)
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Debug key is committed on purpose so every CI debug build can update the
        // previous one. Debug builds use a different applicationId (.debug), so this
        // key can never sign an update of the real app.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val ks = System.getenv("KEYSTORE_FILE")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (System.getenv("KEYSTORE_FILE") != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/quranAssets"))
    sourceSets["main"].res.srcDir(layout.buildDirectory.dir("generated/fontRes"))

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true // BuildConfig.DEBUG gates the debug-only "export verses" tool
    }

    testOptions {
        unitTests.all { it.systemProperty("dataDir", dataDir.absolutePath) }
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

// Ship only what the app reads from data/ (the single source shared with Windows).
val copyQuranAssets by tasks.registering(Copy::class) {
    from(dataDir) { include("verses.json", "surahs.json", "quran-simple.txt") }
    into(layout.buildDirectory.dir("generated/quranAssets"))
}
val copyFonts by tasks.registering(Copy::class) {
    from(dataDir.resolve("fonts")) { include("*.ttf") }
    into(layout.buildDirectory.dir("generated/fontRes/font"))
}
tasks.named("preBuild") { dependsOn(copyQuranAssets, copyFonts) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    // On-device tests (emulator in CI, Firebase Test Lab): see android/app/src/androidTest
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:rules:1.6.1")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
