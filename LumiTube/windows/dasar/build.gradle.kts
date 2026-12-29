plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}
kotlin { jvmToolchain(21); compilerOptions { optIn.add("androidx.compose.ui.ExperimentalComposeUiApi"); optIn.add("androidx.compose.foundation.ExperimentalFoundationApi") } }
sourceSets { main { kotlin.srcDir("src") } ; test { kotlin.srcDir("test") } }
dependencies {
    api(compose.desktop.common)
    api("org.jetbrains.compose.material3:material3:1.13.0")
    api("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    api("com.squareup.okhttp3:okhttp:5.4.0")
    api("org.json:json:20250517")
    api("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")
    api("io.coil-kt.coil3:coil-compose:3.5.0")
    api("io.coil-kt.coil3:coil-network-okhttp:3.5.0")
    implementation("net.java.dev.jna:jna:5.19.1")
    implementation("net.java.dev.jna:jna-platform:5.19.1")
    implementation("org.jetbrains.runtime:jbr-api:1.12.0")
    implementation("org.mp4parser:isoparser:1.9.41")
    implementation("org.mp4parser:muxer:1.9.41")
    testImplementation(kotlin("test-junit"))
}
