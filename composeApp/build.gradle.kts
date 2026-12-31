import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

val appVersion: String = rootProject.file("VERSION").readText().trim()
    .also { require(Regex("""\d+\.\d+\.\d+(-[0-9A-Za-z.]+)?""").matches(it)) { "VERSION: ожидается X.Y.Z[-pre], получено '$it'" } }

val appVersionCore: String = appVersion.substringBefore('-')

val appVersionCode: Int = run {
    val (major, minor, patch) = appVersionCore.split('.').map { it.toInt() }
    val pre = appVersion.substringAfter('-', "")
    val stage = if (pre.isEmpty()) 99 else (Regex("""(\d+)$""").find(pre)?.value?.toInt() ?: 0).coerceIn(0, 98)
    major * 1_000_000 + minor * 10_000 + patch * 100 + stage
}

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val isFdroid: Boolean = providers.gradleProperty("fdroid").isPresent

val generateAppVersion by tasks.registering {
    val out = layout.buildDirectory.dir("generated/appVersion/commonMain/kotlin")
    val version = appVersion
    val selfUpdateEnabled = !isFdroid
    inputs.property("version", version)
    inputs.property("selfUpdateEnabled", selfUpdateEnabled)
    outputs.dir(out)
    doLast {
        val file = out.get().file("dev/local/veil/AppVersion.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |package dev.local.veil
            |
            |/** Сгенерировано из файла VERSION — не редактировать руками. */
            |object AppVersion {
            |    const val NAME: String = "$version"
            |
            |    /** User-Agent подписки по умолчанию. */
            |    const val USER_AGENT: String = "Veil/$version"
            |
            |    /** Отключается при сборке с -Pfdroid (без self-update и REQUEST_INSTALL_PACKAGES). */
            |    const val SELF_UPDATE_ENABLED: Boolean = $selfUpdateEnabled
            |}
            |""".trimMargin(),
        )
    }
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    }

    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_21) }
    }

    sourceSets {
        val commonMain by getting {
            kotlin.srcDir(generateAppVersion)
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation("org.jetbrains.compose.material3:material3:1.9.0-alpha04")
                implementation(compose.materialIconsExtended)
                implementation(compose.ui)
                implementation(compose.components.resources)
                implementation(libs.kotlinx.serialization.json)
                implementation(libs.kotlinx.coroutines.core)

                implementation("androidx.graphics:graphics-shapes:1.1.0")

                implementation("androidx.collection:collection:1.7.0")
            }
        }
        val androidMain by getting {
            dependencies {
                implementation("dev.rikka.shizuku:api:13.1.5")
                implementation("dev.rikka.shizuku:provider:13.1.5")
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.core.ktx)

                implementation(libs.zxing.core)
            }
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
        val commonTest by getting {
            dependencies { implementation(kotlin("test")) }
        }
    }
}

android {
    namespace = "dev.local.veil"
    buildFeatures { aidl = true }
    sourceSets["main"].aidl.srcDir("src/androidMain/aidl")
    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("generated/veilJniLibs"))
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/licenseAssets"))
    compileSdk = 36

    defaultConfig {
        applicationId = "org.veil.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 50899
        versionName = "0.5.8"
        if (!providers.gradleProperty("abiSplits").isPresent) {
            ndk {
                abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64")
            }
        }
    }

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")
    if (!isFdroid) {
        sourceSets["debug"].manifest.srcFile("src/selfUpdate/AndroidManifest.xml")
        sourceSets["release"].manifest.srcFile("src/selfUpdate/AndroidManifest.xml")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    signingConfigs {
        create("release") {
            val store = providers.environmentVariable("VEIL_KEYSTORE").orNull
            if (!store.isNullOrBlank()) {
                storeFile = file(store)
                storePassword = providers.environmentVariable("VEIL_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("VEIL_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("VEIL_KEY_PASSWORD").orNull
            }
        }
    }

    splits {
        abi {
            isEnable = providers.gradleProperty("abiSplits").isPresent
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")

            isUniversalApk = false
        }
    }

    buildTypes {
        val hasReleaseKeystore = !providers.environmentVariable("VEIL_KEYSTORE").orNull.isNullOrBlank()
        debug {
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "Veil Dev"
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        release {
            manifestPlaceholders["appLabel"] = "Veil"
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        create("devRelease") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            manifestPlaceholders["appLabel"] = "Veil Dev"
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            matchingFallbacks += listOf("release")
        }
    }

    dependenciesInfo {
        // Required for F-Droid reproducible builds (omits Google-signed dependency metadata block).
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"

        jniLibs {

            useLegacyPackaging = true
        }
    }
}

compose.desktop {
    application {
        mainClass = "dev.local.veil.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Dmg, TargetFormat.Msi)
            packageName = "Veil"

            packageVersion = appVersionCore.split('.').let { (major, minor, patch) ->
                "${maxOf(major.toInt(), 1)}.$minor.$patch"
            }
        }
    }
}

val copyLicenseAssets by tasks.registering(Copy::class) {
    from(rootProject.file("LICENSE"))
    from(rootProject.file("TRADEMARKS.md"))
    from(rootProject.file("THIRD_PARTY_LICENSES.txt"))
    into(layout.buildDirectory.dir("generated/licenseAssets/licenses"))
}

val fetchVeilCore by tasks.registering(Exec::class) {
    val script = rootProject.file("Scripts/fetch-veil-core.sh")
    inputs.file(script)
    outputs.dir(layout.buildDirectory.dir("generated/veilJniLibs"))
    commandLine("bash", script.absolutePath)
}

tasks.named("preBuild") {
    dependsOn(copyLicenseAssets)
    if (!providers.gradleProperty("skipFetchVeilCore").isPresent) {
        dependsOn(fetchVeilCore)
    }
}
