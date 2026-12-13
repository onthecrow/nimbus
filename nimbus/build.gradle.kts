@file:OptIn(org.jetbrains.kotlin.gradle.ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    // Applies maven-publish itself, and adds signing plus the Central Portal upload on top.
    alias(libs.plugins.mavenPublish)
}

// io.github.<user> is the namespace Maven Central verifies through the GitHub account, so it needs
// no domain of its own. It is effectively permanent once a version is published.
group = "io.github.onthecrow"
version = "0.1.3"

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

    // No iosX64 (the Intel simulator): Compose Multiplatform does not publish that variant and never
    // has — 1.11.1's module metadata lists iosArm64 and iosSimulatorArm64 only, and so does every
    // version back to 1.6.11. Declaring the target here would fail to resolve, not merely go
    // untested. It can be added the day Compose ships it.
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

        // Compose's own lazy-list reuse, run on the desktop JVM: the same LayoutNode and Composer code as on Android.
        jvmTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.compose.uiTest)
            implementation(compose.desktop.currentOs)
        }
    }
}

mavenPublishing {
    // Uploads to the Central Portal (the successor to OSSRH) and signs every artifact, which Maven
    // Central rejects publications without.
    publishToMavenCentral()
    signAllPublications()
    coordinates(group.toString(), "nimbus", version.toString())

    pom {
        name = "Nimbus"
        description = "An animated ring of glowing spikes for any Compose Multiplatform shape, " +
            "rendered outside the composable's bounds. Runs on Android, iOS, Desktop and Web."
        inceptionYear = "2026"
        url = "https://github.com/onthecrow/nimbus"

        // Maven Central requires the licence, developer and SCM blocks below; a publication
        // missing any of them is rejected at validation.
        licenses {
            license {
                name = "The Apache License, Version 2.0"
                url = "https://www.apache.org/licenses/LICENSE-2.0.txt"
                distribution = "https://www.apache.org/licenses/LICENSE-2.0.txt"
            }
        }
        developers {
            developer {
                id = "onthecrow"
                name = "Dmitry Voronov"
                email = "voronov@xaker.ru"
                url = "https://github.com/onthecrow"
            }
        }
        scm {
            url = "https://github.com/onthecrow/nimbus"
            connection = "scm:git:git://github.com/onthecrow/nimbus.git"
            developerConnection = "scm:git:ssh://git@github.com/onthecrow/nimbus.git"
        }
    }
}
