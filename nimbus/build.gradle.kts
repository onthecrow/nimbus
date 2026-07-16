@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    `maven-publish`
}

group = "com.onthecrow"
version = "0.1.0"

kotlin {
    // AgslShader is an expect/actual class, which is still flagged as Beta without this.
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    // --- Every CMP target ---
    androidLibrary {
        namespace = "com.onthecrow.nimbus"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    jvm() // Desktop

    // iOS device and the Apple Silicon simulator, matching the rest of the project. iosX64 (the
    // Intel simulator) is left out: Compose 1.11.1 does not resolve for it in skikoMain.
    iosArm64()
    iosSimulatorArm64()

    wasmJs {
        browser()
    }
    js {
        browser()
    }

    applyDefaultHierarchyTemplate()

    sourceSets {
        // Every Skia-backed target (iOS, Desktop, Web) shares ONE actual of the RuntimeEffect
        // wrapper. Android is the odd one out and brings its own AGSL actual plus the GL fallback.
        val skikoMain by creating { dependsOn(commonMain.get()) }
        listOf("iosMain", "jvmMain", "wasmJsMain", "jsMain").forEach { name ->
            getByName(name).dependsOn(skikoMain)
        }

        commonMain.dependencies {
            // api, not implementation: Color, Shape, Modifier and AnimationSpec are part of the
            // public API, so consumers must see them transitively.
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
        }
    }
}
