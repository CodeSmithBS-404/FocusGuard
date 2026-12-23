import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.exists()) {
        versionPropsFile.inputStream().use { load(it) }
    }
}
val appVersionMajor = versionProps.getProperty("VERSION_MAJOR", "3").toInt()
val appVersionMinor = versionProps.getProperty("VERSION_MINOR", "0").toInt()
val appVersionPatch = versionProps.getProperty("VERSION_PATCH", "0").toInt()
val baseVersionCode = versionProps.getProperty("VERSION_CODE", "4").toInt()
// Optional CI run-number offset when explicitly requested; defaults to strict version.properties code
val appVersionCode = baseVersionCode
val appVersionName = "$appVersionMajor.$appVersionMinor.$appVersionPatch"

android {
    namespace = "com.focusguard.app"
    compileSdk = 35

    defaultConfig {
        // Locked permanent applicationId — never append suffixes or rename across builds
        applicationId = "com.focusguard.app"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Single permanent signing configuration so every build shares the exact same SHA-256 cert.
    // Automatically overridden when GitHub Secrets provide FOCUSGUARD_STORE_FILE / credentials.
    signingConfigs {
        create("persistent") {
            val envStorePath = System.getenv("FOCUSGUARD_STORE_FILE")
            val candidateFile = if (!envStorePath.isNullOrBlank()) {
                file(envStorePath)
            } else {
                file("signing/focusguard-dev.jks")
            }
            if (candidateFile.exists()) {
                storeFile = candidateFile
                storePassword = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() } ?: "focusguard-dev"
                keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "focusguard-dev"
                keyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: "focusguard-dev"
            }
        }
    }

    buildTypes {
        debug {
            val persistentSigning = signingConfigs.getByName("persistent")
            if (persistentSigning.storeFile != null) {
                signingConfig = persistentSigning
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val persistentSigning = signingConfigs.getByName("persistent")
            if (persistentSigning.storeFile != null) {
                signingConfig = persistentSigning
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    debugImplementation(libs.androidx.compose.ui.tooling)
}
