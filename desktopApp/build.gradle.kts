import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

dependencies {
    implementation(project(":shared"))

    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)

    implementation(libs.compose.uiToolingPreview)
    implementation(libs.koin.core)
    implementation(libs.compose.material3)
}

compose.desktop {
    application {
        mainClass = "com.bhaskar.tangle.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "com.bhaskar.tangle"
            packageVersion = "1.0.0"

            macOS {
                bundleID = "com.bhaskar.tangle"
                iconFile.set(project.file("src/main/resources/icons/tangle.icns"))
            }
            windows {
                iconFile.set(project.file("src/main/resources/icons/tangle.ico"))
            }
            linux {
                iconFile.set(project.file("src/main/resources/icons/tangle.png"))
            }
        }
    }
}