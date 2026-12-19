plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val signingPath = providers.environmentVariable("MONO_KEYSTORE_PATH")
val signingPassword = providers.environmentVariable("MONO_KEYSTORE_PASSWORD")

android {
    namespace = "io.github.kenny322.mono"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.kenny322.mono"
        minSdk = 30
        targetSdk = 35
        versionCode = providers.environmentVariable("MONO_VERSION_CODE").orElse("23").get().toInt()
        versionName = providers.environmentVariable("MONO_VERSION_NAME").orElse("1.0.11").get()
    }

    signingConfigs {
        if (signingPath.isPresent) {
            create("mono") {
                storeFile = file(signingPath.get())
                storePassword = signingPassword.get()
                keyAlias = "mono"
                keyPassword = signingPassword.get()
            }
        }
    }

    buildTypes {
        debug { applicationIdSuffix = ".preview" }
        release {
            signingConfig = signingConfigs.findByName("mono")
        }
    }

    buildFeatures { compose = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
