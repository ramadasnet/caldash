import java.time.LocalDate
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

// versionCode = number of commits on the first-parent history of HEAD. Every PR merged into
// master (merge or squash) adds exactly one first-parent commit, so each merge bumps it by 1.
// Override with -Pcaldash.versionCode=N (or CALDASH_VERSIONCODE) when git history is unavailable.
val gitVersionCode: Int = secret("caldash.versionCode").toIntOrNull() ?: run {
    val shallow = providers.exec { commandLine("git", "rev-parse", "--is-shallow-repository") }
        .standardOutput.asText.get().trim()
    check(shallow != "true") { "Shallow git clone: versionCode would be wrong. Fetch full history or set caldash.versionCode." }
    providers.exec { commandLine("git", "rev-list", "--count", "--first-parent", "HEAD") }
        .standardOutput.asText.get().trim().toInt()
}

// versionName = 1.<featureCount>.<YY><DDD> (2-digit year + zero-padded day of year, e.g. 1.4.26350, 1.4.27003). featureCount lives in gradle.properties and is bumped
// by hand in PRs that ship meaningful new features; year and day are taken from the HEAD commit date
// (not the build date) so rebuilding the same commit always yields the same version.
val gitVersionName: String = run {
    val featureCount = secret("caldash.featureCount").toIntOrNull()
        ?: error("caldash.featureCount missing or not a number in gradle.properties")
    val commitDate = providers.exec { commandLine("git", "log", "-1", "--format=%cs") }
        .standardOutput.asText.get().trim()
    val date = LocalDate.parse(commitDate)
    "1.$featureCount.%02d%03d".format(date.year % 100, date.dayOfYear)
}

android {
    namespace = "net.ramadas.caldash"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "net.ramadas.caldash"
        minSdk = 31
        targetSdk = 36
        versionCode = gitVersionCode
        versionName = gitVersionName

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
