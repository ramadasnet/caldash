import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun secret(name: String, default: String = ""): String =
    (localProps.getProperty(name) ?: providers.gradleProperty(name).orNull ?: System.getenv(name.uppercase().replace('.', '_')) ?: default)

android {
    namespace = "net.ramadas.caldash"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "net.ramadas.caldash"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.8.0"

        buildConfigField("String", "WEATHER_URL", "\"${secret("caldash.weatherUrl")}\"")
        buildConfigField("String", "WEATHER_KEY", "\"${secret("caldash.weatherKey")}\"")
        buildConfigField("String", "WEATHER_CLIENT_ID", "\"${secret("caldash.weatherClientId")}\"")
        buildConfigField("String", "PRO_PRODUCT_ID", "\"caldash_pro\"")
    }

    // Release signing (the upload key for Play App Signing), only when configured.
    val releaseSigning = secret("caldash.signing.storeFile").takeIf { it.isNotBlank() }?.let { store ->
        signingConfigs.create("release") {
            storeFile = file(store)
            storePassword = secret("caldash.signing.storePassword")
            keyAlias = secret("caldash.signing.keyAlias")
            keyPassword = secret("caldash.signing.keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig = releaseSigning
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("en", "de", "nl", "fr", "es", "pt")
        generateLocaleConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.billing.ktx)
    implementation(libs.play.services.auth)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.okhttp)
    implementation(libs.haze)
    implementation(libs.haze.glass)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.serialization.json)
}
