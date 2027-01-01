package com.vickvam.lumitube

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Two fingers on a Short. */
@RunWith(AndroidJUnit4::class)
class ZoomTest {
    @Test fun shortGrowsAndShrinks() {
        val i = InstrumentationRegistry.getInstrumentation(); val ctx = i.targetContext; val d = UiDevice.getInstance(i)
        // the app's own player, still waiting: YouTube's has no zoom
        com.vickvam.lumitube.yt.YouTube.instead = { Thread.sleep(60_000); error("uji") }
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/shorts/tPEE9ZwTmy0"), ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertNotNull("Shorts terbuka", d.wait(Until.findObject(By.text("Shorts")), 20_000))
        Thread.sleep(2500)
        val screen = d.findObject(By.pkg(ctx.packageName).depth(0))
        screen.setGestureMargin(d.displayWidth / 5)
        screen.pinchOpen(0.8f, 1500)
        val grown = d.wait(Until.findObject(By.textContains("Ukuran asli")), 4000)
        assertNotNull("diperbesar", grown)
        println("LUMI cubit Shorts: ${grown.text}")
        d.findObject(By.pkg(ctx.packageName).depth(0)).apply { setGestureMargin(d.displayWidth / 5) }.pinchClose(1f, 1500)
        assertTrue("kembali ke ukuran asli", d.wait(Until.gone(By.textContains("Ukuran asli")), 4000))
        println("LUMI cubit Shorts: kembali ke ukuran asli")
    }
}
