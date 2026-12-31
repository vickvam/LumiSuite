import java.util.Properties

plugins { id("org.jetbrains.kotlin.jvm"); id("org.jetbrains.kotlin.plugin.compose"); id("org.jetbrains.kotlin.plugin.serialization"); id("org.jetbrains.compose") }
fun of(f: String, k: String) = Properties().apply { rootProject.file(f).inputStream().use(::load) }.getProperty(k)!!
val v = of("version.properties", "versionName")

// from the base of the Windows apps only what isn't about video or YouTube
val base by tasks.registering(Sync::class) { from("../../../LumiTube/windows/dasar/src") { exclude("**/media/**", "**/Web.kt", "**/Files.kt", "**/Elsewhere.kt") }; into(layout.buildDirectory.dir("dasar")) }
val named by tasks.registering {
    val f = layout.buildDirectory.file("versi/Built.kt"); outputs.file(f); val u = of("../mesin/mesin.properties", "url"); val s = of("../mesin/mesin.properties", "sha256"); inputs.property("x", listOf(v, u, s))
    doLast { f.get().asFile.apply { parentFile.mkdirs() }.writeText("package lumi.assistant.ui\n\nobject Built { const val VERSION = \"$v\"; const val MACHINE = \"$u\"; const val SUM = \"$s\" }\n") }
}
sourceSets { main { kotlin.srcDirs("src", "../../inti/src", "../../jvm", "../../tampilan/src"); kotlin.srcDir(base); kotlin.srcDir(named.map { layout.buildDirectory.dir("versi") }); resources.srcDir("res"); resources.srcDir("../../app/src/main/res") }; test { kotlin.srcDir("test"); kotlin.srcDir("../../../LumiTube/windows/dasar/uji"); kotlin.exclude("**/Laju.kt", "**/Unsur.kt") } }
kotlin { jvmToolchain(21); compilerOptions { optIn.addAll("androidx.compose.ui.ExperimentalComposeUiApi", "androidx.compose.foundation.ExperimentalFoundationApi", "androidx.compose.material3.ExperimentalMaterial3Api") } }
dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.13.0")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("net.java.dev.jna:jna:5.19.1"); implementation("net.java.dev.jna:jna-platform:5.19.1"); implementation("org.jetbrains.runtime:jbr-api:1.12.0")
    testImplementation(kotlin("test-junit"))
}
compose.desktop.application {
    mainClass = "lumi.assistant.pc.MainKt"
    jvmArgs += listOf("-Xmx900m", "-Xms140m", "-Dfile.encoding=UTF-8", "-Dsun.stdout.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED", "-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=\$APPDIR/kelas.jsa")
    nativeDistributions { packageName = "LumiAssistant"; packageVersion = v; vendor = "vickvam"; description = "LumiAssistant"; modules("java.instrument", "java.management", "java.naming", "java.net.http", "jdk.unsupported", "jdk.crypto.ec", "jdk.crypto.mscapi", "jdk.management", "jdk.accessibility", "jdk.charsets"); windows { iconFile.set(rootProject.file("brand/lumiassistant.ico")) } }
    buildTypes.release.proguard { isEnabled.set(false) }
}
// the walk with a real mouse and keyboard, on Windows
tasks.register<JavaExec>("jalan") {
    dependsOn("testClasses"); classpath = sourceSets.test.get().runtimeClasspath; mainClass.set("lumi.assistant.pc.JalanKt"); javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    jvmArgs("-Xmx900m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dlumi.uji=1", "-Dlumi.data=" + layout.buildDirectory.dir("uji-data").get().asFile.path, "-Dlumi.github=http://127.0.0.1:8077", "--enable-native-access=ALL-UNNAMED", "--add-opens=java.desktop/java.awt=ALL-UNNAMED"); args(layout.buildDirectory.dir("foto").get().asFile.path)
}
