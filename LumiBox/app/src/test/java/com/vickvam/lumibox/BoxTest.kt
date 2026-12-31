package com.vickvam.lumibox

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class BoxTest {
    @Test fun `the file that fits is taken`() {
        val all = listOf(Video("a", 240), Video("b", 480), Video("c", 1080))
        assertEquals("c", best(all, 9999).url); assertEquals("b", best(all, 720).url); assertEquals("a", best(all, 360).url)
        // nothing that small: the smallest there is
        assertEquals("a", best(all, 100).url)
        assertEquals("m", best(listOf(Video("m")), 480).url)
    }
    @Test fun `words for times and marks`() {
        assertEquals("1:02:05", clock(3725.4)); assertEquals("0:09", clock(9.9)); assertEquals("1j 16m", long(76)); assertEquals("10m", long(10)); assertEquals("2j", long(120))
        assertEquals("S2:E1", mark("Musim 2", Episode("x", 1, "Satu"))); assertEquals("E3", mark("Semua", Episode("x", 3, "Tiga"))); assertEquals("SU", ageOf(0)); assertEquals("13+", ageOf(13))
    }
    @Test fun `seen to the credits is done`() {
        val f = Film("f", "F")
        assertTrue(Seen(f, at = 95.0, length = 100.0).done); assertFalse(Seen(f, at = 50.0, length = 100.0).done); assertEquals(0.5f, Seen(f, at = 50.0, length = 100.0).part)
    }
    @Test fun `only releases of this app count`() {
        val r = JSONArray("""[{"tag_name":"lumimusic-v9.0.0","assets":[{"name":"LumiMusic-9.0.0.apk","browser_download_url":"https://github.com/vickvam/LumiSuite/releases/download/lumimusic-v9.0.0/LumiMusic-9.0.0.apk"}]},{"tag_name":"lumibox-v1.0.1","assets":[{"name":"LumiBox-1.0.1.apk","size":5,"digest":"sha256:aa","browser_download_url":"https://github.com/vickvam/LumiSuite/releases/download/lumibox-v1.0.1/LumiBox-1.0.1.apk"}]}]""")
        assertEquals("1.0.1", Updater.newest(r, "1.0.0")?.version); assertNull(Updater.newest(r, "1.0.1"))
    }
}
