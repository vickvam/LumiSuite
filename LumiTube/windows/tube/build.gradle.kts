import java.util.Properties

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}
val v = Properties().apply { file("../version.properties").inputStream().use(::load) }.getProperty("versionName")!!

val adapt by tasks.registering(Adapt::class) {
    roots += file("../../core/java"); roots += file("../../app/src/main/java")
    out.set(layout.buildDirectory.dir("bersama"))
    common.set(COMMON)
    take.set(listOf("Store.kt", "Official.kt", "ui/OfficialBar.kt", "Playback.kt", "Reels.kt", "Lineup.kt", "OnAir.kt", "Party.kt", "Recorder.kt", "Downloads.kt", "Updater.kt",
        "yt/Cuts.kt", "yt/Solver.kt", "yt/Subtitles.kt", "yt/Videos.kt", "yt/YouTube.kt",
        "ui/Theme.kt", "ui/Intro.kt", "ui/Parts.kt", "ui/Cards.kt", "ui/Feeds.kt", "ui/Frame.kt", "ui/LiveChat.kt",
        "ui/Browse.kt", "ui/Pages.kt", "ui/Panels.kt", "ui/Pick.kt", "ui/History.kt", "ui/PartyPage.kt", "ui/Watch.kt", "ui/Ripples.kt"))
    rules.set(mapOf(
        "ui/Theme.kt" to WATER,
        "Store.kt" to listOf(
            put("val wifiQuality: Int = if (BuildConfig.TV) 1080 else 720", "val wifiQuality: Int = 720"), put("val background: Boolean = true", "val background: Boolean = false"),
            put("\"mobileQuality\" to JsonPrimitive(480), ", "\"wifiQuality\" to JsonPrimitive(1080), \"background\" to JsonPrimitive(true), "),
            put("val downloadQuality: Int = 720", "val downloadQuality: Int = 1080"),
            put("if (fast) minOf(it, 480) else it", "if (fast) minOf(it, 720) else it"),
        ),
        "Playback.kt" to listOf(
            cut("/** YouTube sends a file asked for whole", "fun thumb(id: String"),
            cut("/** Keeps the sound going in the background"),
            put("PlaybackService.wake(Store.ctx)", ""),
            sub("(?m)^package .*$", "$0\nimport lumi.desk.media.code"),
        ),
        "Reels.kt" to listOf(
            sub("""(?s)    private var view: java\.lang\.ref\.WeakReference.*?    val at get\(\)""", "    fun picture() = exo?.picture()\n    val at get()"),
            sub("(?m)^package .*$", "$0\nimport lumi.desk.media.code"),
        ),
        "Downloads.kt" to listOf(cut("/** Keeps downloads going while the app isn't on screen. */"), put("dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, \"unduhan\")", "dir = File(ctx.filesDir, \"unduhan\")")),
        "Updater.kt" to listOf(
            sub("""private val TAG = .*""", "private val TAG = \"lumitube-windows-v\""), sub("""private val FILE = .*""", "private val FILE = \"LumiTube-Windows\""),
            put("main/LumiTube/\${if (BuildConfig.TV) \"tv/\" else \"\"}version.properties", "main/LumiTube/windows/version.properties"),
            put(".apk", ".exe"), put("c.contentLengthLong.coerceAtLeast(0), null, \"\")", "c.contentLengthLong.coerceAtLeast(0), sum(\"\$url.sha256\"), \"\")"),
            cut("        val (mine, theirs) = keys(", "        return f"),
            put("if (r.sha256 != null && !r.sha256.equals(sum, true))", "if (!r.sha256.equals(sum, true))"),
            sub("""(?s)    @Suppress\("DEPRECATION"\)\s+private fun keys.*""", "    private fun sum(url: String) = open(url, 12_000).inputStream.bufferedReader().readText().trim().substringBefore(' ')\n\n    fun install(ctx: Context, f: File) = lumi.desk.Installer.run(f)\n}\n"),
        ),
        "yt/Solver.kt" to listOf(
            put("    private val main = Handler(Looper.getMainLooper())\n    private var web: WebView? = null\n", ""),
            sub("""(?s)    private class Bridge .*""", "    private fun run(ask: String) = lumi.desk.Web.solve(ask, com.vickvam.lumitube.solverCode())\n}\n"),
            sub("""@SuppressLint\("StaticFieldLeak"\)\n""", ""),
        ),
        "ui/Parts.kt" to listOf(
            put("Still(c, Modifier.width(148.dp), 12.dp)", "Still(c, Modifier.width(LocalThumb.current), 12.dp)"),
            put("style = Type.action.copy(lineHeight = Type.body.lineHeight), maxLines = 2", "style = if (LocalThumb.current > 200.dp) Type.title else Type.action.copy(lineHeight = Type.body.lineHeight), maxLines = 2"),
        ),
        "ui/Cards.kt" to listOf(
            sub("""(?s)AndroidView\(\{ TextureView\(it\)\.apply \{ isOpaque = false \}\.also\(Previews::show\) \}, (Modifier\.layout \{.*?\n        \}), onRelease = [^\n]*\n""", "lumi.desk.media.Picture(exo, $1)\n"),
            put("fun BigCard(c: Clip, onMenu: (Clip) -> Unit, onChannel: ((String) -> Unit)? = null, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().combinedClickable", "fun BigCard(c: Clip, onMenu: (Clip) -> Unit, onChannel: ((String) -> Unit)? = null, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().peeks(c).clip(RoundedCornerShape(18.dp)).combinedClickable"),
            put("padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp)", "padding(8.dp)"),
        ),
        "ui/Frame.kt" to listOf(put("ImageRequest.Builder(LocalContext.current)", "ImageRequest.Builder(coil3.compose.LocalPlatformContext.current)")),
        "ui/Browse.kt" to listOf(
            cut("/** Plays the uppermost video once the list stands still.", "// ---------- search ----------"),
            cut("@Composable\nfun SearchPage(", "@Composable\nprivate fun Results("),
            put("private fun Results(", "internal fun Results("), put("private fun Options(", "internal fun Options("),
            put("PlayWhereItStops(p.scroll, active) { key -> p.clips.firstOrNull { it.id == key } }", ""),
            put("clipsOf(p, true, nav.menu", "clipsOf(p, false, nav.menu"), put("nav.reels(p.clips, p.clips.indexOf(c)) else Now.play(c, l)", "nav.reels(p.clips, p.clips.indexOf(c)) else Now.play(c)"),
            sub("""items\(s\.clips, key = \{ it\.id \}, contentType = \{ "clip" \}\) \{ c -> SmallCard\(c, nav\.menu, com\.vickvam\.lumitube\.about\(c, false\)\) \{ (.*?) \} \}\n""", "cells(s.clips, nav) { c -> $1 }\n"),
            put("strong = !Store.follows(id), modifier = Modifier.fillMaxWidth())", "strong = !Store.follows(id))"),
            put(".chunked(3), key = { \"w\" + it[0].id }", ".chunked(Grid.shorts), key = { \"w\" + it[0].id }"), put("repeat(3 - three.size)", "repeat(Grid.shorts - three.size)"),
        ),
        "ui/Pages.kt" to listOf(
            sub("""val BOTTOM = .*""", "val BOTTOM = PaddingValues(bottom = 110.dp)"),
            cut("@OptIn(ExperimentalMaterial3Api::class)\n@Composable\nfun Following(", "@Composable\nfun Collection("),
            cut("@Composable\nfun SettingsPage(", "/** Asks about a new version"),
            put("                    Pill(\"Masuk di TV\", androidx.compose.material.icons.Icons.Rounded.Tv) { onTv = true }\n", ""), put("    if (onTv) TvSheet { onTv = false }\n", ""),
            put("private fun UpdateRow", "internal fun UpdateRow"), put("private fun Group", "internal fun Group"), put("private fun Pick(", "internal fun Pick("), put("private fun Toggle", "internal fun Toggle"),
            put("Kalau Android meminta izin memasang aplikasi, izinkan LumiTube, lalu tekan Pasang lagi.", "LumiTube menutup diri sebentar, memasang versi baru, lalu terbuka lagi."),
            put("menyalin ke galeri", "menyalin ke folder Video"), put("di galeri", "di folder Video"), put("dari galeri", "dari folder Video"),
        ),
        "ui/PartyPage.kt" to emptyList<String>(),
        "ui/Watch.kt" to listOf(
            cut("val MINI = 62.dp", "@Composable\nprivate fun Captions("),
            cut("@Composable\nprivate fun Controls(", "@Composable\nprivate fun PlayerMenu("),
            cut("/** What stands under the video. */", "/** All of the playlist, with repeating and mixing. */"),
            put("private fun ", "internal fun "),
        ),
        "ui/Ripples.kt" to listOf(
            sub("""AndroidView\(\{ TextureView\(it\)\.also\(slot\.exo::setVideoTextureView\) \}, (Modifier\.shaped \{ slot\.ratio \}), onRelease = \{[^}]*\}\)""", "lumi.desk.media.Picture(slot.exo, $1)"),
            cut("    // another app in front: silent, and on again when you're back", "    DisposableEffect(active, index, base == null)"),
            put("userScrollEnabled = !large && !talk", "userScrollEnabled = false"),
        ),
    ))
}
sourceSets { main { kotlin.srcDir(adapt); kotlin.srcDir("src"); resources.srcDir("res"); resources.srcDir("../../core/res"); resources.srcDir("../../core/assets") }; test { kotlin.srcDir("test"); kotlin.srcDir("../dasar/uji") } }
kotlin { jvmToolchain(21); compilerOptions { optIn.add("androidx.compose.ui.ExperimentalComposeUiApi"); optIn.add("androidx.compose.foundation.ExperimentalFoundationApi"); optIn.add("androidx.compose.material3.ExperimentalMaterial3Api") } }

val named by tasks.registering {
    val f = layout.buildDirectory.file("versi/BuildConfig.kt"); outputs.file(f); inputs.property("v", v)
    doLast { f.get().asFile.apply { parentFile.mkdirs() }.writeText("package com.vickvam.lumitube\n\nobject BuildConfig { const val VERSION_NAME = \"$v\"; const val TV = false; val BUILD_TYPE = if (System.getProperty(\"lumi.uji\") != null) \"smoke\" else \"release\" }\n") }
}
kotlin.sourceSets.main { kotlin.srcDir(named.map { layout.buildDirectory.dir("versi") }) }

dependencies { implementation(project(":dasar")); implementation(compose.desktop.currentOs); testImplementation(kotlin("test-junit")) }

compose.desktop.application {
    mainClass = "com.vickvam.lumitube.MainKt"
    jvmArgs += listOf("-Xmx900m", "-Dfile.encoding=UTF-8", "-Dsun.stdout.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED", "-Xms160m",
        // the classes as they were when it was packed (tools/kemas.sh); made anew at the end where they no longer fit
        "-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=\$APPDIR/kelas.jsa")
    nativeDistributions {
        packageName = "LumiTube"; packageVersion = v; vendor = "vickvam"; description = "LumiTube"
        appResourcesRootDir.set(layout.projectDirectory.dir("alat"))
        modules("java.instrument", "java.management", "java.naming", "java.sql", "jdk.httpserver", "jdk.unsupported", "jdk.crypto.ec", "jdk.crypto.mscapi", "jdk.management", "jdk.accessibility")
        windows { iconFile.set(file("../brand/lumitube.ico")) }
    }
    buildTypes.release.proguard { isEnabled.set(false) }
}

// the walk with a real mouse and keyboard, on Windows
tasks.register<JavaExec>("jalan") {
    dependsOn("testClasses"); classpath = sourceSets.test.get().runtimeClasspath; mainClass.set("com.vickvam.lumitube.JalanKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    // the test server's virtual graphics chip gives up under the video
    jvmArgs("-Dskiko.renderApi=SOFTWARE")
    jvmArgs("-Xmx900m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dcompose.application.resources.dir=" + file("alat/windows-x64").path, "-Dlumi.uji=1", "-Dlumi.diam=1", "-Dlumi.data=" + layout.buildDirectory.dir("uji-data").get().asFile.path, "-Dlumi.media=" + layout.buildDirectory.dir("uji-media").get().asFile.path, "--enable-native-access=ALL-UNNAMED", "--add-opens=java.desktop/java.awt=ALL-UNNAMED")
    args(layout.buildDirectory.dir("foto").get().asFile.path)
}

// how smooth it is, measured
tasks.register<JavaExec>("laju") {
    dependsOn("testClasses"); classpath = sourceSets.test.get().runtimeClasspath; mainClass.set("com.vickvam.lumitube.laju.LajuKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    jvmArgs("-Dskiko.fps.enabled=true", "-Dskiko.fps.periodSeconds=2.0", "-Xmx900m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dcompose.application.resources.dir=" + file("alat/windows-x64").path, "-Dlumi.uji=1", "-Dlumi.diam=1", "-Dlumi.data=" + layout.buildDirectory.dir("uji-data").get().asFile.path, "-Dlumi.media=" + layout.buildDirectory.dir("uji-media").get().asFile.path, "--enable-native-access=ALL-UNNAMED", "--add-opens=java.desktop/java.awt=ALL-UNNAMED")
    args(layout.buildDirectory.dir("foto-laju").get().asFile.path)
}

// whether it can be heard: the only one that isn't silent
tasks.register<JavaExec>("suara") {
    dependsOn("testClasses"); classpath = sourceSets.test.get().runtimeClasspath; mainClass.set("com.vickvam.lumitube.laju.SuaraKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    jvmArgs("-Xmx900m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dcompose.application.resources.dir=" + file("alat/windows-x64").path, "-Dlumi.uji=1", "-Dlumi.data=" + layout.buildDirectory.dir("uji-data").get().asFile.path, "-Dlumi.media=" + layout.buildDirectory.dir("uji-media").get().asFile.path, "--enable-native-access=ALL-UNNAMED", "--add-opens=java.desktop/java.awt=ALL-UNNAMED")
    args(layout.buildDirectory.dir("foto-suara").get().asFile.path)
}
