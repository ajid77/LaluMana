import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val privateSettings = Properties().apply {
    val settingsFile = rootProject.file("secrets.properties")
    if (settingsFile.exists()) settingsFile.inputStream().use { load(it) }
}
fun setting(name: String, fallback: String): String =
    privateSettings.getProperty(name)
        ?: providers.gradleProperty(name).orNull
        ?: System.getenv(name)
        ?: fallback

android {
    namespace = "my.muslimmaps"
    compileSdk = 37

    defaultConfig {
        applicationId = "my.muslimmaps"
        minSdk = 24
        targetSdk = 35
        versionCode = 600
        versionName = "6.0.0"
        buildConfigField("String", "SUPABASE_URL", "\"${setting("SUPABASE_URL", "https://tgynlojavslepppbobfs.supabase.co")}\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"${setting("SUPABASE_PUBLISHABLE_KEY", "sb_publishable_DSxGwX_-hqqejvnctw2GNg_bx4cJcv1")}\"")
        val mapsKey = setting("MAPS_API_KEY", "YOUR_GOOGLE_MAPS_API_KEY")
        manifestPlaceholders["MAPS_API_KEY"] = mapsKey
        buildConfigField("String", "MAPS_API_KEY", "\"$mapsKey\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${setting("GOOGLE_WEB_CLIENT_ID", "")}\"")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    val releaseStorePath = setting("RELEASE_STORE_FILE", "").trim()
    val releaseStorePass = setting("RELEASE_STORE_PASSWORD", "").trim()
    val releaseKeyAlias = setting("RELEASE_KEY_ALIAS", "").trim()
    val releaseKeyPass = setting("RELEASE_KEY_PASSWORD", "").trim()
    val resolvedReleaseStore = releaseStorePath
        .takeIf { it.isNotEmpty() }
        ?.let { rootProject.file(it) }
        ?.takeIf { it.exists() }

    signingConfigs {
        if (resolvedReleaseStore != null &&
            releaseStorePass.isNotEmpty() &&
            releaseKeyAlias.isNotEmpty() &&
            releaseKeyPass.isNotEmpty()
        ) {
            create("release") {
                storeFile = resolvedReleaseStore
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.core:core-ktx:1.17.0")

    implementation("com.google.android.gms:play-services-maps:19.2.0")
    implementation("com.google.android.gms:play-services-location:21.4.0")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("androidx.car.app:app:1.7.0")
    implementation("androidx.car.app:app-projected:1.7.0")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
