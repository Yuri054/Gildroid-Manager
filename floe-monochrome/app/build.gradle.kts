import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.floe.app"
    compileSdk = 35

    defaultConfig {
        // A separate app from Floe: it can be installed beside it, with its own data and identity.
        applicationId = "io.github.yuri054.floe.monochrome"
        minSdk = 26
        targetSdk = 35
        versionCode = 88
        versionName = "1.11.0"
        // Which commit this APK was built from, shown in Settings and crash reports.
        buildConfigField("String", "COMMIT", "\"${System.getenv("GITHUB_SHA")?.take(7) ?: "local"}\"")
    }

    // Release signing. CI writes keystore.properties (storeFile, storePassword,
    // keyAlias, keyPassword) from repository secrets; it is git-ignored. Without
    // it, release builds fall back to the debug key so they still install.
    val keystoreFile = rootProject.file("keystore.properties")
    if (keystoreFile.exists()) {
        val props = Properties()
        keystoreFile.inputStream().use { props.load(it) }
        signingConfigs.create("release") {
            storeFile = rootProject.file(props.getProperty("storeFile"))
            storePassword = props.getProperty("storePassword")
            keyAlias = props.getProperty("keyAlias")
            keyPassword = props.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            // R8 full mode shrinks and optimises the code; Compose's bundled
            // baseline profiles are installed by profileinstaller, so the app
            // starts and scrolls like a precompiled one from the first launch.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    packaging {
        resources.excludes += setOf(
            "META-INF/*.version",
            "META-INF/**/LICENSE*",
            "kotlin/**",
            "DebugProbesKt.bin",
        )
    }
    lint {
        checkReleaseBuilds = false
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.media3.exoplayer)
    // Internet radio stations that stream over HLS.
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.session)
    implementation(libs.media3.datasource)
    implementation(libs.media3.database)
    implementation(libs.coil.compose)
    implementation(libs.androidx.palette)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    // Android's org.json is a stub in local unit tests.
    testImplementation(libs.org.json)
}
