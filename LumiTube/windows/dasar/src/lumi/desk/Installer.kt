package lumi.desk

import java.io.File

/** Hands over to the new version's own installer, which waits for the app to be gone and opens it again. */
object Installer {
    /** Closes the app properly first */
    var leave: () -> Unit = {}
    fun run(f: File) {
        if (!isWindows) return
        runCatching { ProcessBuilder(f.path, "/SILENT", "/SUPPRESSMSGBOXES", "/NORESTART", "/LAGI=1").start() }.onSuccess { leave() }.onFailure { Toast.say("Pemasang tidak bisa dibuka"); Log.w("update", "pasang", it) }
    }
}
