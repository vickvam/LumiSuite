package com.vickvam.lumitube

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vickvam.lumitube.yt.Solver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs today's player code of YouTube through the solver, in the phone's own WebView. */
@RunWith(AndroidJUnit4::class)
class SolverTest {
    @Test fun opensLocks() {
        Solver.start(InstrumentationRegistry.getInstrumentation().targetContext)
        assertTrue(Solver.stamp() > 20000)
        val sig = ('A'..'Z').joinToString("") + ('a'..'z').joinToString("") + "0123456789-_=" + ('A'..'Z').joinToString("")
        val n = "ZdZIqFPQK-Ty8wId"
        val t = System.currentTimeMillis()
        val (s, m) = Solver.solve(listOf(sig), listOf(n))
        println("LUMI pemecah ${System.currentTimeMillis() - t} ms: ${s[sig]} | ${m[n]}")
        assertNotEquals(sig, s[sig]); assertTrue(s.getValue(sig).length > 60)
        assertNotEquals(n, m[n]); assertTrue(m.getValue(n).length > 5)
        // the prepared code gives the same
        assertEquals(s, Solver.solve(listOf(sig), emptyList()).first)
    }
}
