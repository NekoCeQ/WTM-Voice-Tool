import java.io.File
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.wtmt.voicechanger"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.wtmt.voicechanger"
        minSdk = 26
        targetSdk = 35
        versionCode = 109
        versionName = "2.12.6.8"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val officialSigningSha256 = (System.getenv("OFFICIAL_SIGNING_SHA256") ?: "")
            .trim()
            .replace(":", "")
            .uppercase()
        buildConfigField("String", "OFFICIAL_SIGNING_SHA256", "\"$officialSigningSha256\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH")?.trim()
            if (!keystorePath.isNullOrBlank() && File(keystorePath).exists()) {
                storeFile = File(keystorePath)
                storeType = "PKCS12"
                storePassword = (System.getenv("CLEAN_KEYSTORE_PASSWORD") ?: System.getenv("KEYSTORE_PASSWORD"))?.trim()
                keyAlias = (System.getenv("CLEAN_KEY_ALIAS") ?: System.getenv("KEY_ALIAS"))?.trim()
                keyPassword = (System.getenv("CLEAN_KEY_PASSWORD") ?: System.getenv("KEY_PASSWORD") ?: storePassword)?.trim()
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val requireReleaseSigning = (
                System.getenv("REQUIRE_RELEASE_SIGNING")
                    ?: project.findProperty("requireReleaseSigning")?.toString()
            )?.trim()?.equals("true", ignoreCase = true) == true
            val customRelease = signingConfigs.getByName("release")
            signingConfig = when {
                customRelease.storeFile != null -> customRelease
                requireReleaseSigning -> throw org.gradle.api.GradleException(
                    "Release signing is required (REQUIRE_RELEASE_SIGNING=true), but KEYSTORE_PATH is not configured or does not exist."
                )
                else -> signingConfigs.getByName("debug")
            }
        }
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta"
            matchingFallbacks += listOf("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            excludes += "/META-INF/BC*.SF"
            excludes += "/META-INF/BC*.DSA"
            excludes += "/META-INF/BC*.RSA"
            merges += listOf("META-INF/LICENSE", "META-INF/NOTICE")
        }
    }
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
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.graphics.path)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.libsu.core)
    implementation(libs.haze)
    implementation(libs.libadb.android) {
        exclude(group = "com.github.MuntashirAkon.spake2-java", module = "spake2-android")
    }
    implementation(libs.spake2.java)
    implementation(libs.conscrypt.android)
    implementation(libs.bcpkix)
    implementation(libs.okhttp)
    implementation(libs.unrar5j)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.ui.tooling)
}
