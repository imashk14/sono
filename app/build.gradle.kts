import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "dev.imashk.sono"
    compileSdk {
        version = release(37)
    }

    val appVersionName = providers.gradleProperty("versionName").orNull
        ?.takeIf { it.isNotBlank() }
        ?: providers.environmentVariable("VERSION_NAME").orNull?.takeIf { it.isNotBlank() }
        ?: "0.1.0"
    val appVersionCode = (
        providers.gradleProperty("versionCode").orNull
            ?: providers.environmentVariable("VERSION_CODE").orNull
        )
        ?.trim()
        ?.toIntOrNull()
        ?.takeIf { it > 0 }
        ?: 1

    defaultConfig {
        applicationId = "dev.imashk.sono"
        minSdk = 31
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePropertiesText = providers.fileContents(
        rootProject.layout.projectDirectory.file("keystore.properties"),
    ).asText.orNull
    val keystoreProperties = Properties().apply {
        keystorePropertiesText?.let { load(it.reader()) }
    }

    fun signingProp(propKey: String, envKey: String): String? =
        providers.environmentVariable(envKey).orNull?.takeIf { it.isNotBlank() }
            ?: keystoreProperties.getProperty(propKey)?.takeIf { it.isNotBlank() }

    val releaseStoreFilePath = signingProp("storeFile", "KEYSTORE_FILE")
    val releaseStorePassword = signingProp("storePassword", "KEYSTORE_PASSWORD")
    val releaseKeyAlias = signingProp("keyAlias", "KEY_ALIAS")
    val releaseKeyPassword = signingProp("keyPassword", "KEY_PASSWORD")
    val releaseKeystoreFile = releaseStoreFilePath?.let { rootProject.file(it) }
    val hasReleaseSigning = (releaseKeystoreFile?.exists() == true) &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()
    val useDebugSigningFallback = providers.environmentVariable("SIGNING_FALLBACK_DEBUG")
        .orNull
        .equals("true", ignoreCase = true)

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            } else if (useDebugSigningFallback) {
                signingConfig = signingConfigs.getByName("debug")
            }
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":core:data"))
    implementation(project(":core:media"))
    implementation(project(":core:ui"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.profileinstaller)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
