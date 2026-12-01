plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// The merge gate that does not need an Android SDK: protocol, crypto and codec tests.
tasks.register("verify") {
    group = "verification"
    description = "Run the pure-Kotlin core test suite."
    dependsOn(":core:test")
}
