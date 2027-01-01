import java.util.Properties

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}
val v = Properties().apply { file("version.properties").inputStream().use(::load) }.getProperty("versionName")!!

// built together with LumiTube's, from LumiTube/windows
val adapt by tasks.registering(Adapt::class) {
    roots += file("../app/src/main/java")
    out.set(layout.buildDirectory.dir("bersama"))
    common.set(COMMON)
    take.set(listOf("Store.kt", "Official.kt", "Player.kt", "Party.kt", "Downloads.kt", "Copies.kt", "Updater.kt", "yt/Lyrics.kt", "yt/Music.kt", "yt/Solver.kt", "yt/YouTube.kt",
        "ui/Theme.kt", "ui/Intro.kt", "ui/Parts.kt", "ui/Verses.kt", "ui/Home.kt", "ui/Library.kt", "ui/Detail.kt", "ui/Find.kt", "ui/Pick.kt", "ui/PartyPage.kt", "ui/Setup.kt", "ui/PlayerView.kt"))
    rules.set(mapOf(
        "ui/Theme.kt" to WATER,
        "Store.kt" to listOf(
            put("val even: Boolean = true", "val even: Boolean = false"), put("val afterClose: Boolean = true", "val afterClose: Boolean = false"),
            put("mapOf(\"radioList\"", "mapOf(\"even\" to JsonPrimitive(true), \"afterClose\" to JsonPrimitive(true), \"radioList\""),
        ),
        "Player.kt" to listOf(
            cut("/** YouTube slows a file down", "/** A song in the queue; the same one"),
            cut("/** Keeps the music going in the background"),
            // the equalizer is made of mpv's filters there
            put("package com.vickvam.lumimusic\n", "package com.vickvam.lumimusic\n\nimport lumi.desk.media.BassBoost\nimport lumi.desk.media.Equalizer\n"),
            sub("""(?s)val sound = object .*?generateAudioSessionId\(\)""", "exo = Sources.player()"),
            put("if (p.playWhenReady && !going) PlaybackService.wake(Store.ctx)\n", "\n"),
            put("; exo.skipSilenceEnabled = on", ""),
        ),
        "Copies.kt" to listOf(
            put("const val FOLDER = \"Music/LumiMusic\"", "val FOLDER get() = folder.path"),
            sub("""val needsLeave get\(\) = .*""", "val needsLeave get() = false"),
            sub("""runCatching \{ if \(at\.startsWith\("content:"\)\).*""", "File(at).delete()"),
            sub("""(?s)        val temp = File\(Store\.ctx\.cacheDir, "salinan\.tmp"\).*?/\*\* What a song's file says about itself\. \*/""", "        return copyOf(d, about)\n    }\n}\n\n/** What a song's file says about itself. */"),
        ),
        "Downloads.kt" to listOf(cut("/** The music that's on the phone itself. */"), put("dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, \"unduhan\")", "dir = File(ctx.filesDir, \"unduhan\")")),
        "Updater.kt" to listOf(
            sub("""private val TAG = .*|private const val TAG = .*""", "private val TAG = \"lumimusic-windows-v\""), sub("""private val FILE = .*|private const val FILE = .*""", "private val FILE = \"LumiMusic-Windows\""),
            put("main/LumiMusic/version.properties", "main/LumiMusic/windows/version.properties"),
            put(".apk", ".exe"), put("c.contentLengthLong.coerceAtLeast(0), null, \"\")", "c.contentLengthLong.coerceAtLeast(0), sum(\"\$url.sha256\"), \"\")"),
            cut("        val (mine, theirs) = keys(", "        return f"),
            put("if (r.sha256 != null && !r.sha256.equals(sum, true))", "if (!r.sha256.equals(sum, true))"),
            sub("""(?s)    @Suppress\("DEPRECATION"\)\s+private fun keys.*""", "    private fun sum(url: String) = open(url, 12_000).inputStream.bufferedReader().readText().trim().substringBefore(' ')\n\n    fun install(ctx: Context, f: File) = lumi.desk.Installer.run(f)\n}\n"),
        ),
        "yt/Solver.kt" to listOf(
            put("    private val main = Handler(Looper.getMainLooper())\n    private var web: WebView? = null\n", ""),
            sub("""(?s)    private class Bridge .*""", "    private fun run(ask: String) = lumi.desk.Web.solve(ask, com.vickvam.lumimusic.solverCode())\n}\n"),
            sub("""@SuppressLint\("StaticFieldLeak"\)\n""", ""),
        ),
        "ui/Parts.kt" to listOf(put("swipe: Boolean = true", "swipe: Boolean = false")),
        "ui/Home.kt" to listOf(
            sub("""val BELOW = .*""", "val BELOW = 30.dp"),
            cut("@Composable\nfun Home(nav: Nav)", "@OptIn(ExperimentalMaterial3Api::class)\n@Composable\nprivate fun Feed("),
            put("private fun Feed(", "internal fun Feed("),
            put("HorizontalPager(pager, Modifier.own()", "lumi.desk.Turning(pager, Modifier.own()"),
            put("songs.chunked(9)", "songs.chunked(dial() * 2)"), put("pages[i].chunked(3)", "pages[i].chunked(dial())"), put("repeat(3 - three.size)", "repeat(dial() - three.size)"),
            put("ways.chunked(2)", "ways.chunked(if (Grid.tiles > 3) 4 else 2)"), put("Header(\"Jelajah\") { Tap(Icons.Rounded.Search, \"Cari\") { nav.go(Place.Find()) } }", "Header(\"Jelajah\")"),
            put("s.moods.chunked(2)", "s.moods.chunked(Grid.tiles)"), put("s.cards.chunked(2)", "s.cards.chunked(Grid.tiles)"), put("if (two.size == 1) Spacer(Modifier.weight(1f))", "repeat(Grid.tiles - two.size) { Spacer(Modifier.weight(1f)) }"),
        ),
        "ui/Detail.kt" to listOf(
            cut("/** The head of any list: its cover", "/** An icon with its name under it. */"),
            put("aspectRatio(1.02f)", "aspectRatio(2.7f)"), put("swipe = !mayMove || held.value == null", "swipe = false"),
            sub("""    val ask = rememberLauncherForActivityResult.*\n""", ""), put("{ ask.launch(Files.permission) }", ""),
            sub("""import androidx\.activity\.compose\.rememberLauncherForActivityResult\n""", ""), put("PhoneAndroid", "Computer"),
            sub(""" \{ Tap\(Icons\.Rounded\.Search, "Cari"\) \{ nav\.go\(Place\.Find\(\)\) \} \}""", ""),
        ),
        "ui/Find.kt" to listOf(cut("@Composable\nfun SearchPage(", "/** The best find, larger than the rest. */"), put("private fun Top(", "internal fun Top("), sub("""import androidx\.activity\.compose\.rememberLauncherForActivityResult\n""", "")),
        "ui/Setup.kt" to listOf(
            cut("@Composable\nfun SetupPage(", "private fun room(mb: Int)"), cut("/** Whether links to YouTube Music open here", "/** Presets by how high a band is"),
            put("private val REGIONS", "internal val REGIONS"), put("private fun ", "internal fun "), sub("""import androidx\.activity\.compose\.rememberLauncherForActivityResult\n""", ""),
            put("Kalau Android meminta izin memasang aplikasi, izinkan LumiMusic, lalu tekan Pasang lagi.", "LumiMusic menutup diri sebentar, memasang versi baru, lalu terbuka lagi."),
        ),
        "ui/PlayerView.kt" to listOf(
            cut("val MINI = 64.dp", "private val Tides"), cut("@Composable\nprivate fun Full(", "private val TABS"), cut("/** What comes next, the words, and what's like it: drawn up", "/** The queue: drag to reorder"),
            put("private fun ", "internal fun "),
        ),
    ))
}
sourceSets { main { kotlin.srcDir(adapt); kotlin.srcDir("src"); resources.srcDir("res"); resources.srcDir("../app/src/main/res"); resources.srcDir("../app/src/main/assets") }; test { kotlin.srcDir("test"); kotlin.srcDir("../../LumiTube/windows/dasar/uji") } }
kotlin { jvmToolchain(21); compilerOptions { optIn.add("androidx.compose.ui.ExperimentalComposeUiApi"); optIn.add("androidx.compose.foundation.ExperimentalFoundationApi"); optIn.add("androidx.compose.material3.ExperimentalMaterial3Api") } }

val named by tasks.registering {
    val f = layout.buildDirectory.file("versi/BuildConfig.kt"); outputs.file(f); inputs.property("v", v)
    doLast { f.get().asFile.apply { parentFile.mkdirs() }.writeText("package com.vickvam.lumimusic\n\nobject BuildConfig { const val VERSION_NAME = \"$v\"; val BUILD_TYPE = if (System.getProperty(\"lumi.uji\") != null) \"smoke\" else \"release\" }\n") }
}
kotlin.sourceSets.main { kotlin.srcDir(named.map { layout.buildDirectory.dir("versi") }) }

dependencies { implementation(project(":dasar")); implementation(compose.desktop.currentOs); implementation("net.jthink:jaudiotagger:3.0.1"); testImplementation(kotlin("test-junit")) }

compose.desktop.application {
    mainClass = "com.vickvam.lumimusic.MainKt"
    jvmArgs += listOf("-Xmx700m", "-Dfile.encoding=UTF-8", "-Dsun.stdout.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED", "-Xms160m",
        // the classes as they were when it was packed (tools/kemas.sh); made anew at the end where they no longer fit
        "-XX:+AutoCreateSharedArchive", "-XX:SharedArchiveFile=\$APPDIR/kelas.jsa")
    nativeDistributions {
        packageName = "LumiMusic"; packageVersion = v; vendor = "vickvam"; description = "LumiMusic"
        appResourcesRootDir.set(layout.projectDirectory.dir("alat"))
        modules("java.instrument", "java.management", "java.naming", "java.sql", "jdk.httpserver", "jdk.unsupported", "jdk.crypto.ec", "jdk.crypto.mscapi", "jdk.management", "jdk.accessibility")
        windows { iconFile.set(file("brand/lumimusic.ico")) }
    }
    buildTypes.release.proguard { isEnabled.set(false) }
}

// the walk with a real mouse and keyboard, on Windows
tasks.register<JavaExec>("jalan") {
    dependsOn("testClasses"); classpath = sourceSets.test.get().runtimeClasspath; mainClass.set("com.vickvam.lumimusic.JalanKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    // the test server's virtual graphics chip gives up under the video
    jvmArgs("-Dskiko.renderApi=SOFTWARE")
    jvmArgs("-Xmx900m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dcompose.application.resources.dir=" + file("alat/windows-x64").path, "-Dlumi.uji=1", "-Dlumi.diam=1", "-Dlumi.data=" + layout.buildDirectory.dir("uji-data").get().asFile.path, "-Dlumi.media=" + layout.buildDirectory.dir("uji-media").get().asFile.path, "--enable-native-access=ALL-UNNAMED", "--add-opens=java.desktop/java.awt=ALL-UNNAMED")
    args(layout.buildDirectory.dir("foto").get().asFile.path)
}

// how smooth it is, measured
tasks.register<JavaExec>("laju") {
    dependsOn("testClasses"); classpath = sourceSets.test.get().runtimeClasspath; mainClass.set("com.vickvam.lumimusic.laju.LajuKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    jvmArgs("-Dskiko.fps.enabled=true", "-Dskiko.fps.periodSeconds=2.0", "-Xmx900m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dcompose.application.resources.dir=" + file("alat/windows-x64").path, "-Dlumi.uji=1", "-Dlumi.diam=1", "-Dlumi.data=" + layout.buildDirectory.dir("uji-data").get().asFile.path, "-Dlumi.media=" + layout.buildDirectory.dir("uji-media").get().asFile.path, "--enable-native-access=ALL-UNNAMED", "--add-opens=java.desktop/java.awt=ALL-UNNAMED")
    args(layout.buildDirectory.dir("foto-laju").get().asFile.path)
}

// whether it can be heard: the only one that isn't silent
tasks.register<JavaExec>("suara") {
    dependsOn("testClasses"); classpath = sourceSets.test.get().runtimeClasspath; mainClass.set("com.vickvam.lumimusic.laju.SuaraKt")
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(21)) })
    jvmArgs("-Xmx900m", "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dcompose.application.resources.dir=" + file("alat/windows-x64").path, "-Dlumi.uji=1", "-Dlumi.data=" + layout.buildDirectory.dir("uji-data").get().asFile.path, "-Dlumi.media=" + layout.buildDirectory.dir("uji-media").get().asFile.path, "--enable-native-access=ALL-UNNAMED", "--add-opens=java.desktop/java.awt=ALL-UNNAMED")
    args(layout.buildDirectory.dir("foto-suara").get().asFile.path)
}
