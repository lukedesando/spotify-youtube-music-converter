import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { stream ->
            load(stream)
        }
    }
}

fun String.asBuildConfigString(): String {
    return "\"${replace("\\", "\\\\").replace("\"", "\\\"")}\""
}

android {
    namespace = "com.lukedesando.spotifyyoutubemusiclinker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lukedesando.spotifyyoutubemusiclinker"
        minSdk = 23
        targetSdk = 35
        val buildNumber = providers.gradleProperty("ciBuildNumber").orNull?.toInt()
        versionCode = (buildNumber ?: 0) + 1
        versionName = if (buildNumber == null) "0.1.0" else "0.1.$buildNumber"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField(
            "String",
            "RESOLVER_BASE_URL",
            (localProperties.getProperty("resolverBaseUrl") ?: "").asBuildConfigString(),
        )
    }

    buildTypes {
        getByName("release") {
            buildConfigField("String", "RESOLVER_BASE_URL", "\"\"")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("androidx.core:core:1.13.1")
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
