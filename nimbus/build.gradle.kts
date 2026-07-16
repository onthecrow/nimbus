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
    // AgslShader реализован через expect/actual class — глушим Beta-warning.
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    // --- Все CMP-таргеты ---
    androidLibrary {
        namespace = "com.onthecrow.nimbus"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    jvm() // Desktop (JVM)

    // iOS device + Apple-Silicon-симулятор (как и остальной проект; iosX64/Intel-симулятор — легаси).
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
        // Общий source set для всех Skia-бэкендов (iOS / Desktop / Web): ОДИН actual
        // Skia-обёртки RuntimeEffect на всех них. Android — свой actual (AGSL + GL-фолбэк).
        val skikoMain by creating { dependsOn(commonMain.get()) }
        listOf("iosMain", "jvmMain", "wasmJsMain", "jsMain").forEach { name ->
            getByName(name).dependsOn(skikoMain)
        }

        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
        }
    }
}
