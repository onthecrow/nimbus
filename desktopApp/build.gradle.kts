import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvm {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
    }

    sourceSets {
        jvmMain.dependencies {
            implementation(project(":shared"))
            implementation(compose.desktop.currentOs)

            // Supplies Dispatchers.Main on the JVM, backed by the AWT event queue. Compose Desktop
            // does not bring it in, and without it anything that touches the main dispatcher —
            // here the sample's ViewModel — dies at startup with "Module with the Main dispatcher
            // is missing". Version is pinned to what coroutines-core resolves to; a mismatch
            // between the two is itself a startup failure.
            implementation(libs.kotlinx.coroutines.swing)
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.onthecrow.nimbus.sample.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "Nimbus"
            packageVersion = "1.0.0"
        }
    }
}
