plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Phones are arm64; pass -Pabis=arm64-v8a,x86_64 to also run on an emulator.
val abis = (findProperty("abis") as String? ?: "arm64-v8a").split(",")

android {
    namespace = "com.daybook.app"
    compileSdk = 37
    ndkVersion = "27.1.12297006"
    defaultConfig {
        applicationId = "com.daybook.app"
        minSdk = 31
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
        ndk { abiFilters += abis }
        buildConfigField("String", "API", "\"${findProperty("daybookApi") ?: "https://daybook-server.vercel.app"}\"")
    }
    signingConfigs {
        // Release signing comes from the environment; without it the debug key is used.
        create("release") {
            val store = System.getenv("DAYBOOK_KEYSTORE")
            if (store != null) {
                storeFile = file(store)
                storePassword = System.getenv("DAYBOOK_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("DAYBOOK_KEY_ALIAS")
                keyPassword = System.getenv("DAYBOOK_KEYSTORE_PASSWORD")
            }
        }
    }
    buildTypes {
        debug { applicationIdSuffix = ".test" }
        release {
            // Drops the library code the app never calls.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (System.getenv("DAYBOOK_KEYSTORE") != null) "release" else "debug")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
}

val rootDir = rootProject.projectDir
val jniOut = layout.buildDirectory.dir("rust/jni")
val bindingsOut = layout.buildDirectory.dir("rust/kotlin")

abstract class RustTask : Exec() {
    @get:OutputDirectory abstract val out: DirectoryProperty
    init { outputs.upToDateWhen { false } }
}

val cargoAndroid = tasks.register<RustTask>("cargoAndroid") {
    out.set(jniOut)
    workingDir = rootDir
    environment("ANDROID_NDK_HOME", androidComponents.sdkComponents.ndkDirectory.get().asFile.absolutePath)
    commandLine(
        listOf("cargo", "ndk") + abis.flatMap { listOf("-t", it) } +
            listOf("-P", "31", "-o", jniOut.get().asFile.absolutePath, "build", "--release", "-p", "daybook_core", "--lib")
    )
}

val cargoHost = tasks.register<Exec>("cargoHost") {
    workingDir = rootDir
    commandLine("cargo", "build", "-p", "daybook_core", "--lib")
}

val uniffiBindings = tasks.register<RustTask>("uniffiBindings") {
    dependsOn(cargoHost)
    out.set(bindingsOut)
    workingDir = rootDir
    commandLine(
        "cargo", "run", "-q", "-p", "daybook_core", "--bin", "uniffi-bindgen", "--",
        "generate", "--library", "target/debug/libdaybook_core.so",
        "--language", "kotlin", "--no-format", "--out-dir", bindingsOut.get().asFile.absolutePath,
    )
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(cargoAndroid, RustTask::out)
        variant.sources.kotlin?.addGeneratedSourceDirectory(uniffiBindings, RustTask::out)
    }
}

dependencies {
    val compose = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(compose)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.core:core:1.19.1")
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation("net.java.dev.jna:jna:5.19.1@aar")
}
