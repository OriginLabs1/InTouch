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
            // v0.1 keeps the release build unminified on purpose: predictable stack traces
            // and no R8/reflection surprises in the first signed build. Size is tracked in
            // docs/DESIGN.md; shrinking is a v0.2 gate, not a release-day gamble.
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
            "META-INF/DEPENDENCIES",
            "META-INF/LICENSE",
            "META-INF/LICENSE.txt",
            "META-INF/NOTICE",
            "META-INF/NOTICE.txt",
            "META-INF/AL2.0",
            "META-INF/LGPL2.1",
        )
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

    testImplementation(libs.junit)
}
