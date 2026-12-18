import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// `api.baseUrl` from the git-ignored local.properties; the default is the emulator's alias for the host.
// Read through a provider, so the file's content is a configuration cache input.
val apiBaseUrl: String = providers
    .fileContents(rootProject.layout.projectDirectory.file("local.properties"))
    .asText
    .map { text -> Properties().apply { load(StringReader(text)) }.getProperty("api.baseUrl").orEmpty().trim() }
    .orElse("")
    .get()
    .ifEmpty { "http://10.0.2.2:3000/" }
    .let { if (it.endsWith("/")) it else "$it/" }

android {
    namespace = "com.avramenko.tableapp"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.avramenko.tableapp"
        minSdk = 28
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    implementation(project(":data"))
    implementation(project(":ui"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.koin.android)
}
