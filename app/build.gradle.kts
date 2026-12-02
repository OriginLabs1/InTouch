import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val intouchVersion = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val intouchVersionName = requireNotNull(intouchVersion.getProperty("versionName")) { "versionName missing" }
val intouchVersionCode = requireNotNull(intouchVersion.getProperty("versionCode")?.toIntOrNull()) {
    "versionCode missing or not an integer"
}

android {
    namespace = "net.cculture.intouch"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "net.cculture.intouch"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = intouchVersionCode
        versionName = intouchVersionName

        ndk {
            // iroh ships 16 KB-aligned native code for all Android ABIs. Ship the two
            // that phones actually use; the emulator-only x86 builds would add ~29 MB.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        buildConfigField("String", "SOURCE_URL", "\"https://github.com/OriginLabs1/InTouch\"")
        buildConfigField("String", "WEBSITE_URL", "\"https://intouch.cculture.net\"")
        buildConfigField("boolean", "IS_FOSS", "true")

    }

    val keystorePath = System.getenv("INTOUCH_KEYSTORE_PATH")
        ?: System.getenv("ANDROID_KEYSTORE_PATH")
    signingConfigs {
        if (!keystorePath.isNullOrBlank()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("INTOUCH_KEYSTORE_PASSWORD")
                    ?: System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("INTOUCH_KEY_ALIAS")
                    ?: System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("INTOUCH_KEY_PASSWORD")
                    ?: System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // v0.3 keeps the release build unminified on purpose: predictable stack traces
            // and no R8/reflection surprises while the iroh transport is new. Shrinking is
            // tracked in the roadmap; the APK is bigger because of the native transport.
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
        warningsAsErrors = false
        disable += setOf("ExpiredTargetSdkVersion", "GradleDependency", "AndroidGradlePluginVersion")
    }

    packaging {
        resources.excludes += setOf(
            // iroh's JVM jar carries desktop libraries next to the Kotlin API. Android gets
            // its own .so files from the iroh-android AAR, so these are 62 MB of dead weight.
            "linux-*/**",
            "darwin-*/**",
            "win32-*/**",
            "META-INF/DEPENDENCIES",
            "META-INF/LICENSE",
            "META-INF/LICENSE.txt",
            "META-INF/NOTICE",
            "META-INF/NOTICE.txt",
            "META-INF/AL2.0",
            "META-INF/LGPL2.1",
            "META-INF/INDEX.LIST",
            "META-INF/*.SF",
            "META-INF/*.DSA",
            "META-INF/*.RSA",
        )
        jniLibs {
            useLegacyPackaging = false
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)

    implementation(libs.zxing.core)
    implementation(libs.zxing.android.embedded)

    implementation(libs.iroh.android)

    testImplementation(libs.junit)
    // iroh-android ships the Android JNA native and excludes the desktop one, but
    // local JVM tests load JNA from the classpath and need its jnidispatch resource.
    testImplementation("net.java.dev.jna:jna:5.15.0")
}
