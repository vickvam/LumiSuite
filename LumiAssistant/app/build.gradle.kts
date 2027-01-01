import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val version = Properties().apply { rootProject.file("version.properties").inputStream().use(::load) }
val machine = Properties().apply { rootProject.file("mesin/mesin.properties").inputStream().use(::load) }

android {
    namespace = "com.vickvam.lumiassistant"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.vickvam.lumiassistant"
        minSdk = 26
        targetSdk = 36
        versionCode = version.getProperty("versionCode").toInt()
        versionName = version.getProperty("versionName")
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        buildConfigField("String", "MACHINE", "\"${machine.getProperty("url")}\"")
        buildConfigField("String", "MACHINE_SUM", "\"${machine.getProperty("sha256")}\"")
    }
    // The release key comes from the environment. Without it the release build stays unsigned.
    signingConfigs {
        System.getenv("LUMITUBE_KEYSTORE")?.let { path -> create("release") { storeFile = file(path); storePassword = System.getenv("LUMITUBE_KEYSTORE_PASSWORD"); keyAlias = "lumitube"; keyPassword = System.getenv("LUMITUBE_KEYSTORE_PASSWORD") } }
    }
    buildTypes {
        release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"); signingConfig = signingConfigs.findByName("release") }
        // The release code with the debug key, for tests on an emulator
        create("smoke") { initWith(getByName("release")); signingConfig = signingConfigs.getByName("debug") }
    }
    // the core and the pages are the same on Windows
    sourceSets.getByName("main") { kotlin.directories += listOf("../inti/src", "../tampilan/src") }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"; jniLibs.useLegacyPackaging = true }
}
kotlin { compilerOptions { optIn.addAll("androidx.compose.foundation.ExperimentalFoundationApi", "androidx.compose.material3.ExperimentalMaterial3Api") } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("me.zhanghai.android.libarchive:library:1.1.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
}
