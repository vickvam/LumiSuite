package com.vickvam.lumimusic

/** What the phone told on the way to another app, for when the small window doesn't come. Nothing about you, only names of events. Kept nowhere. */
object Notes {
    private val all = ArrayDeque<String>()
    private val time = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.ROOT)
    @Synchronized fun add(s: String) { android.util.Log.i("Lumi", s); all.addLast(time.format(java.util.Date()) + " " + s); while (all.size > 260) all.removeFirst() }
    @Synchronized fun text() = "LumiMusic ${BuildConfig.VERSION_NAME}, Android ${android.os.Build.VERSION.RELEASE} (${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n" + all.joinToString("\n")
}
