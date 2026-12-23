import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

group = "com.prathyushin.musicgallery"
version = "6.1.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.prathyushin.musicgallery.desktop.MainKt"

        nativeDistributions {
            targetFormats(
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Deb,
                TargetFormat.Rpm
            )
            packageName = "Music Gallery"
            packageVersion = "6.1.0"
            description = "Music Gallery — Offline-first Liquid Glass audio player for Desktop"
            vendor = "Music Gallery"
            copyright = "Copyright (c) 2026 Music Gallery"
            licenseFile.set(rootProject.file("TERMS.md"))

            modules("java.desktop", "java.logging")

            windows {
                menu = true
                shortcut = true
                dirChooser = true
                perUserInstall = true
                menuGroup = "Music Gallery"
                upgradeUuid = "9c3d8a2e-7b41-4e6f-a910-5c812e4b7f21"
                iconFile.set(project.file("src/main/resources/icon.ico"))
            }

            linux {
                packageName = "music-gallery"
                debMaintainer = "Music Gallery <releases@musicgallery.app>"
                menuGroup = "AudioVideo"
                appCategory = "AudioVideo"
                rpmLicenseType = "MIT"
                iconFile.set(project.file("src/main/resources/icon.png"))
            }
        }
    }
}
