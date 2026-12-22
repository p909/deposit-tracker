import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Подпись release-сборки задаётся переменными окружения; без них release APK остаётся неподписанным.
val keystorePath: String? = System.getenv("DEPOSITS_KEYSTORE_PATH")
val keystorePassword: String? = System.getenv("DEPOSITS_KEYSTORE_PASSWORD")
val keystoreAlias: String? = System.getenv("DEPOSITS_KEY_ALIAS")
val keystoreKeyPassword: String? = System.getenv("DEPOSITS_KEY_PASSWORD")

android {
    namespace = "ru.nekrasav.deposits"
    // Библиотеки Compose из актуального BOM требуют минорную версию SDK 37.1.
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "ru.nekrasav.deposits"
        // Минимальная версия — Android 14: проверки версии системы в коде не нужны.
        minSdk = 34
        targetSdk = 36
        versionCode = 11
        versionName = "1.10"
    }

    signingConfigs {
        if (keystorePath != null && keystorePassword != null && keystoreAlias != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                keyAlias = keystoreAlias
                keyPassword = keystoreKeyPassword ?: keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // Релизный APK называется по проекту и версии: deposit-tracker-1.8.apk.
    androidComponents {
        onVariants { variant ->
            if (variant.buildType == "release") {
                variant.outputs.forEach { output ->
                    output.outputFileName.set("deposit-tracker-${output.versionName.get()}.apk")
                }
            }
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
}

room {
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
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
    implementation(libs.androidx.compose.material.icons.core)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
}
