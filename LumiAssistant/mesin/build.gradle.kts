plugins { id("org.jetbrains.kotlin.jvm"); id("org.jetbrains.kotlin.plugin.serialization") }
kotlin { jvmToolchain(21) }
sourceSets { main { kotlin.srcDirs("src", "../inti/src", "../jvm") }; test { kotlin.srcDir("../inti/uji") } }
dependencies { implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0"); implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0") }
// one file that runs by itself, the same to the last byte each time it's made
tasks.register<Jar>("sejar") {
    dependsOn("classes"); archiveFileName.set("LumiMesin.jar"); destinationDirectory.set(layout.buildDirectory); isPreserveFileTimestamps = false; isReproducibleFileOrder = true; duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest { attributes("Main-Class" to "lumi.assistant.mesin.MainKt") }
    from(sourceSets.main.get().output); from({ configurations.runtimeClasspath.get().map { zipTree(it) } }) { exclude("META-INF/*.SF", "META-INF/*.RSA", "META-INF/versions/9/module-info.class", "module-info.class") }
}
tasks.register("jalur") { dependsOn("testClasses"); doLast { println("JALUR " + sourceSets.test.get().runtimeClasspath.asPath) } }
