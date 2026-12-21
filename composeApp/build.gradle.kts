import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(projects.shared)

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)

            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)

            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
        }

        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.core.splashscreen)
            implementation(libs.koin.android)

            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
            implementation("com.google.android.gms:play-services-wearable:18.2.0")

            implementation(libs.androidx.glance.appwidget)
            implementation(libs.androidx.glance.material3)

            implementation("androidx.media3:media3-exoplayer:1.4.1")
            // Needed to play the HLS playlist (.m3u8) served by the engine
            implementation("androidx.media3:media3-exoplayer-hls:1.4.1")
            implementation("androidx.media3:media3-ui:1.4.1")
            implementation("androidx.media3:media3-common:1.4.1")
        }

        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.uiTestJUnit4)
                implementation(compose.desktop.currentOs)
                implementation(kotlin("test"))
            }
        }

        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(projects.shared)
                implementation(libs.kotlinx.coroutines.swing)

                // Reproductor VLCj para Desktop (PC/Mac)
                implementation("uk.co.caprica:vlcj:4.8.2")
            }
        }
    }
}

android {
    namespace = "com.frange.zigurat"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.frange.zigurat"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 30
        versionName = "0.9.814"
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true // Outpace is executed from nativeLibraryDir
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    // Release signing. The key comes from environment variables (CI secrets or a local shell);
    // without them the release build is left unsigned and the debug build is used instead.
    val signingKeystore = System.getenv("ZIGURAT_KEYSTORE")
    if (signingKeystore != null && file(signingKeystore).exists()) {
        signingConfigs {
            create("release") {
                storeFile = file(signingKeystore)
                storePassword = System.getenv("ZIGURAT_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ZIGURAT_KEY_ALIAS") ?: "zigurat"
                keyPassword = System.getenv("ZIGURAT_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Configuración para empaquetado Desktop con soporte para esquemas URI (acestream://)
val composeExtension = extensions.getByType<org.jetbrains.compose.ComposeExtension>()
composeExtension.desktop {
    application {
        mainClass = "com.frange.zigurat.MainKt"
        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Pkg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe
            )

            // VLCj allocates video buffers through sun.misc.Unsafe (module jdk.unsupported),
            // which jpackage's trimmed runtime omits -> audio but no video.
            modules("jdk.unsupported", "jdk.httpserver")

            packageName = "Zigurat Player"
            // Installer metadata only: macOS requires a major version above zero. The app version is AppInfo.VERSION.
            packageVersion = "1.0.0"

            outputBaseDir.set(project.layout.buildDirectory.dir("../../dist"))
            appResourcesRootDir.set(project.layout.projectDirectory.dir("src/desktopMain/resources"))

            // Configuración del protocolo URL Scheme para macOS
            windows {
                iconFile.set(project.file("icons/icon.ico"))
            }
            linux {
                iconFile.set(project.file("icons/icon.png"))
            }
            macOS {
                bundleID = "com.frange.zigurat.app"
                iconFile.set(project.file("icons/icon.icns"))
                infoPlist {
                    extraKeysRawXml = """
                        <key>NSLocalNetworkUsageDescription</key>
                        <string>Zigurat Player se conecta a tu servidor de la lista, a la televisión y a otros equipos de la red local.</string>
                        <key>CFBundleURLTypes</key>
                        <array>
                            <dict>
                                <key>CFBundleURLName</key>
                                <string>AceStream Protocol</string>
                                <key>CFBundleURLSchemes</key>
                                <array>
                                    <string>acestream</string>
                                </array>
                            </dict>
                        </array>
                    """.trimIndent()
                }
            }
        }
    }
}

dependencies {
    debugImplementation(compose.uiTooling)
}