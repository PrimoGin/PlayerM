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

    // Lõi lấy từ readerPM (PikPak, NAS) và mã hoá DPAPI trên Windows
    implementation("org.json:json:20240303")
    implementation("com.hierynomus:smbj:0.13.0")
    implementation("commons-net:commons-net:3.11.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("net.java.dev.jna:jna-platform:5.14.0")

    // Trình phát video (VLC qua vlcj)
    implementation("uk.co.caprica:vlcj:4.8.3")
}

kotlin {
    jvmToolchain(17)
}

// SubAI dùng API Java của sherpa-onnx v2.0.4 (Apache-2.0). CI lấy mã nguồn vào build/sherpa-java
// (git clone thưa, chỉ thư mục java-api) rồi biên dịch chung với PlayerM.
sourceSets {
    main {
        java.srcDir(layout.buildDirectory.dir("sherpa-java/sherpa-onnx/java-api/src/main/java"))
    }
}

// Mã nguồn Java có tiếng Việt: ép UTF-8 (runner Windows mặc định dùng windows-1252).
tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}

compose.desktop {
    application {
        mainClass = "app.playerm.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            // Chỉ các module JDK cần (HANDOFF mục 22, cách 4; trước đây includeAllModules = true, 105 MB).
            // jdeps trên các jar của build-21: java.base, java.desktop, java.instrument, java.naming, java.net.http,
            // java.security.jgss, java.sql, jdk.httpserver, jdk.unsupported. Thêm phần chỉ dùng lúc chạy: jdk.crypto.ec
            // (TLS https), jdk.crypto.mscapi (kho chứng chỉ Windows), jdk.localedata (tên tiếng bằng tiếng Việt trong
            // Langs), jdk.charsets, jdk.zipfs, jdk.accessibility, java.management, jdk.net, jdk.security.auth.
            // SubAI --check (CI) kiểm các module này có trong bản đóng gói.
            modules(
                "java.base", "java.desktop", "java.instrument", "java.naming", "java.net.http", "java.security.jgss",
                "java.sql", "jdk.httpserver", "jdk.unsupported", "jdk.crypto.ec", "jdk.crypto.mscapi", "jdk.localedata",
                "jdk.charsets", "jdk.zipfs", "jdk.accessibility", "java.management", "jdk.net", "jdk.security.auth",
            )
            packageName = "PlayerM"
            packageVersion = "1.0.0"
            windows {
                menuGroup = "PlayerM"
                console = false
                // Biểu tượng PlayerM.exe (cuộn phim, Sơn chọn 21/12/2026)
                iconFile.set(project.file("packaging/icon.ico"))
                upgradeUuid = "6f1c2a7e-3b9d-4c55-9a7e-1d2f0c4b8e11"
            }
        }
    }
}

// Copy VLC (CI tải vào build/vlc-staging/vlc) vào app image: <app>/app/resources/vlc.
// Launcher đặt -Dcompose.application.resources.dir=$APPDIR\resources, với $APPDIR là thư mục app.
val bundleVlc by tasks.registering(Copy::class) {
    from(layout.buildDirectory.dir("vlc-staging/vlc"))
    into(layout.buildDirectory.dir("compose/binaries/main/app/PlayerM/app/resources/vlc"))
    onlyIf { layout.buildDirectory.dir("vlc-staging/vlc").get().asFile.exists() }
}

// Chương trình đi kèm của SubAI (CI tải vào build/subai-staging): ffmpeg, sherpa (DLL), sherpa-dml. llama-server và
// yt-dlp không còn đóng kèm: app tải khi cần.
// Vào app image: <app>/app/resources/subai.
val bundleSubAi by tasks.registering(Copy::class) {
    from(layout.buildDirectory.dir("subai-staging"))
    into(layout.buildDirectory.dir("compose/binaries/main/app/PlayerM/app/resources/subai"))
    onlyIf { layout.buildDirectory.dir("subai-staging").get().asFile.exists() }
}

tasks.matching { it.name == "createDistributable" }.configureEach {
    finalizedBy(bundleVlc, bundleSubAi)
}
