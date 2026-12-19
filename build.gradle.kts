import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "app.playerm"
version = "0.1.0"

repositories {
    mavenCentral()
    google()
    maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material)
}

kotlin {
    jvmToolchain(17)
}

compose.desktop {
    application {
        mainClass = "app.playerm.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "PlayerM"
            packageVersion = "1.0.0"
            windows {
                menuGroup = "PlayerM"
                upgradeUuid = "6f1c2a7e-3b9d-4c55-9a7e-1d2f0c4b8e11"
            }
        }
    }
}
