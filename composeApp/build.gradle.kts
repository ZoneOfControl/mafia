import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

// Версія — одна на всі платформи. Щоб гравцям прийшло оновлення, збільш обидва числа.
val appVersionCode = 15
val appVersionName = "1.7.7"

// Адресу Firebase "вшиваємо" при збірці: gradle ... -PmafiaServer=https://...
val defaultServer = (project.findProperty("mafiaServer") as String?)?.trim() ?: ""

// Збірка для Google Play: gradle ... -Pplay=true. У ній немає перевірки оновлень через APK —
// застосунки з Play мають оновлюватися лише через сам Play.
val playBuild = (project.findProperty("play") as String?) == "true"

// Crashlytics і Analytics працюють лише в Android і лише коли поруч лежить google-services.json
// (у GitHub Actions його створює крок збірки із секрету GOOGLE_SERVICES_JSON).
// Без файлу гра збирається й працює як раніше, просто без статистики.
val firebaseConfigured = file("google-services.json").exists()
if (firebaseConfigured) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

val genBuildInfo by tasks.registering {
    val out = layout.buildDirectory.dir("buildinfo")
    inputs.property("v", "$appVersionCode/$appVersionName/$defaultServer/$playBuild/$firebaseConfigured")
    outputs.dir(out)
    doLast {
        val f = out.get().file("ua/mafia/game/BuildInfo.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(
            "package ua.mafia.game\n\nobject BuildInfo {\n" +
                "    const val VERSION_CODE = $appVersionCode\n" +
                "    const val VERSION_NAME = \"$appVersionName\"\n" +
                "    const val DEFAULT_SERVER = \"$defaultServer\"\n" +
                "    const val PLAY = $playBuild\n" +
                "    const val FIREBASE = $firebaseConfigured\n}\n"
        )
    }
}

kotlin {
    androidTarget { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    jvm("desktop") { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("mafia")
        browser {
            commonWebpackConfig { outputFileName = "mafia.js" }
        }
        binaries.executable()
    }

    sourceSets {
        all { languageSettings.optIn("kotlin.time.ExperimentalTime") }
        commonMain {
            kotlin.srcDir(genBuildInfo)
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(compose.ui)
                implementation(compose.components.resources)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
                implementation("io.ktor:ktor-client-core:3.3.1")
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.10.1")
            implementation("com.android.billingclient:billing-ktx:8.0.0")
            // Play Billing тягне старий androidx.fragment 1.1.0 — Play Console скаржиться на застарілий SDK
            implementation("androidx.fragment:fragment:1.9.1")
            implementation("androidx.core:core-ktx:1.16.0")
            implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
            implementation("io.ktor:ktor-client-okhttp:3.3.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
            implementation(project.dependencies.platform("com.google.firebase:firebase-bom:33.16.0"))
            implementation("com.google.firebase:firebase-analytics")
            implementation("com.google.firebase:firebase-crashlytics")
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
                implementation("io.ktor:ktor-client-okhttp:3.3.1")
            }
        }
        wasmJsMain.dependencies {
            implementation("io.ktor:ktor-client-js:3.3.1")
        }
    }
}

android {
    namespace = "ua.mafia.game"
    compileSdk = 36
    defaultConfig {
        applicationId = "ua.mafia.game"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }
    signingConfigs {
        // Паролі не зберігаються в коді: беруться зі змінних середовища
        // (у GitHub Actions — із Secrets) або з ~/.gradle/gradle.properties.
        create("release") {
            fun secret(name: String) = System.getenv(name) ?: (project.findProperty(name) as String?)
            val f = secret("MAFIA_KEYSTORE_FILE")
            if (f != null) {
                storeFile = file(f)
                storePassword = secret("MAFIA_STORE_PASSWORD")
                keyAlias = secret("MAFIA_KEY_ALIAS") ?: "mafia"
                keyPassword = secret("MAFIA_KEY_PASSWORD") ?: secret("MAFIA_STORE_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
                ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.resources {
    packageOfResClass = "ua.mafia.game.res"
}

compose.desktop {
    application {
        mainClass = "ua.mafia.game.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg)
            packageName = "Mafia"
            packageVersion = appVersionName.split(".").let { (it + listOf("0", "0")).take(3) }.joinToString(".")
            description = "Онлайн-гра «Мафія»"
            vendor = "ZoneOfControl"
            modules("java.instrument", "java.prefs", "jdk.unsupported", "java.naming", "jdk.crypto.ec")
            macOS {
                bundleID = "ua.mafia.game"
                dockName = "Мафія"
                iconFile.set(project.file("icon.icns"))
                appCategory = "public.app-category.board-games"
                infoPlist {
                    extraKeysRawXml = """
                        <key>LSSupportsGameMode</key>
                        <true/>
                        <key>NSHighResolutionCapable</key>
                        <true/>
                    """.trimIndent()
                }
            }
        }
    }
}

// Локально (без доступу до nodejs.org) можна взяти встановлений Node: -PlocalNode=/шлях/до/node-dir
(project.findProperty("localNode") as String?)?.let { dir ->
    rootProject.plugins.withType<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsRootPlugin> {
        rootProject.the<org.jetbrains.kotlin.gradle.targets.wasm.nodejs.WasmNodeJsEnvSpec>().apply {
            download.set(false)
            installationDirectory.set(file(dir))
        }
    }
}

