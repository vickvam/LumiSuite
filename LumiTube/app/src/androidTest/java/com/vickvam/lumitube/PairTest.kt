package com.vickvam.lumitube

import android.webkit.CookieManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** The whole way of the sign-in from the phone to the television, over the network, with a session that isn't real. */
@RunWith(AndroidJUnit4::class)
class PairTest {
    private fun waitFor(what: String, ms: Long = 30_000, ok: () -> Boolean) { val end = System.currentTimeMillis() + ms; while (!ok()) { if (System.currentTimeMillis() > end) error("Tidak terjadi: $what (HP ${PairPhone.problem}, TV ${PairTv.problem})"); Thread.sleep(150) } }

    @Test fun phoneSignsTelevisionIn() {
        val i = InstrumentationRegistry.getInstrumentation(); val ctx = i.targetContext
        val arrived = CountDownLatch(1)
        i.runOnMainSync {
            CookieManager.getInstance().run { setCookie("https://www.youtube.com", "SAPISID=uji/abc; Domain=.youtube.com; Path=/; Secure"); setCookie("https://www.youtube.com", "LOGIN_INFO=uji:x=y; Domain=.youtube.com; Path=/; Secure") }
            PairTv.open { arrived.countDown() }
        }
        try {
            Thread.sleep(1500)
            i.runOnMainSync { PairPhone.look(ctx) }
            waitFor("TV ditemukan") { PairPhone.found.any { it.serviceName.startsWith("LumiTube TV") } }
            i.runOnMainSync { PairPhone.call(ctx, PairPhone.found.first { it.serviceName.startsWith("LumiTube TV") }) }
            waitFor("angka di kedua layar") { PairPhone.digits != null && PairTv.digits != null }
            assertEquals(PairPhone.digits, PairTv.digits)
            i.runOnMainSync { CookieManager.getInstance().setCookie("https://www.youtube.com", "PREF=uji; Domain=.youtube.com; Path=/; Secure"); PairPhone.answer(true) }
            assertTrue("sesi sampai di TV", arrived.await(20, TimeUnit.SECONDS)); waitFor("HP diberi tahu") { PairPhone.done }
            android.util.Log.i("LUMI", "LUMI masuk di TV: ok ${PairTv.name}")
        } finally { i.runOnMainSync { PairPhone.stop(); PairTv.close(); CookieManager.getInstance().removeAllCookies(null) } }
    }
}
