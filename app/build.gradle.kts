plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

val sideBySide = providers.gradleProperty("jogicSideBySide").orNull == "true"

android {
    namespace = "com.jogic.studio"
    compileSdk = 35
    defaultConfig {
        applicationId = if (sideBySide) "com.jogic.studio.video" else "com.jogic.studio"
        manifestPlaceholders["studioLabel"] = if (sideBySide) "JOGIC STUDIO Video" else "JOGIC STUDIO"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.8.1"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.media3:media3-transformer:1.5.1")
}
