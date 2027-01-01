package com.vickvam.lumiassistant

import android.os.ParcelFileDescriptor
import lumi.assistant.inti.Trouble
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import java.io.File
import java.io.InputStream

/** RAR, 7z and what else libarchive knows. One file at a time passes through the cache. */
fun opener(cache: File): (File, (String, InputStream) -> Unit) -> Unit = { f, each ->
    val t = File.createTempFile("isi", null, cache.apply { mkdirs() }); val a = Archive.readNew()
    try {
        Archive.setCharset(a, "UTF-8".toByteArray()); Archive.readSupportFilterAll(a); Archive.readSupportFormatAll(a); Archive.readOpenFileName(a, f.path.toByteArray(), 65536)
        while (true) {
            val e = Archive.readNextHeader(a); if (e == 0L) break
            if (ArchiveEntry.filetype(e) != ArchiveEntry.AE_IFREG) continue
            if (ArchiveEntry.isEncrypted(e)) throw Trouble("Arsip ini dikunci kata sandi")
            val n = ArchiveEntry.pathnameUtf8(e) ?: ArchiveEntry.pathname(e)?.let { String(it) } ?: continue
            if (ArchiveEntry.size(e) > cache.usableSpace - 300_000_000) throw Trouble("Ruang penyimpanan tidak cukup untuk membuka arsip ini")
            ParcelFileDescriptor.open(t, ParcelFileDescriptor.MODE_READ_WRITE or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE).use { Archive.readDataIntoFd(a, it.fd) }
            t.inputStream().use { each(n, it) }
        }
    } finally { runCatching { Archive.readFree(a) }; t.delete() }
}
