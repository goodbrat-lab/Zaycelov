import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val openTopoKey: String = localProps.getProperty("OPENTOPOGRAPHY_API_KEY", "")
val githubRepo: String = System.getenv("ZAYCELOV_GITHUB_REPO")
    ?: localProps.getProperty("GITHUB_REPO", "goodbrat-lab/Zaycelov")

val ksPath: String? = System.getenv("ZAYCELOV_KEYSTORE_PATH")
    ?: localProps.getProperty("RELEASE_STORE_FILE")?.takeIf { it.isNotBlank() }
val ksPass: String = System.getenv("ZAYCELOV_KEYSTORE_PASSWORD")
    ?: localProps.getProperty("RELEASE_STORE_PASSWORD", "")
val keyAliasName: String = System.getenv("ZAYCELOV_KEY_ALIAS")
    ?: localProps.getProperty("RELEASE_KEY_ALIAS", "")
val keyPass: String = System.getenv("ZAYCELOV_KEY_PASSWORD")
    ?: localProps.getProperty("RELEASE_KEY_PASSWORD", "")

android {
    namespace = "ru.zaycelov.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "ru.zaycelov.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 15
        versionName = "3.7.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "OPENTOPOGRAPHY_API_KEY", "\"$openTopoKey\"")
        buildConfigField("String", "GITHUB_REPO", "\"$githubRepo\"")
    }

    signingConfigs {
        if (ksPath != null && rootProject.file(ksPath).exists() && ksPass.isNotBlank()) {
            create("releaseConsistent") {
                storeFile = rootProject.file(ksPath)
                storePassword = ksPass
                keyAlias = keyAliasName
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("releaseConsistent")?.let {
                signingConfig = it
            }
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("releaseConsistent")
                ?: signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.datastore)
    implementation(libs.androidx.datastore.preferences)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp.core)
    implementation(libs.okhttp.logging)

    implementation(libs.maplibre.sdk)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
