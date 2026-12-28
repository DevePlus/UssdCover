package ps.ussdcover

import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Structural log only: callers must never pass dialog text or typed input. */
object Diag {
    private val lines = ArrayDeque<String>()

    @Synchronized fun log(s: String) {
        Log.i("UssdCover", s)
        if (lines.lastOrNull()?.substringAfter(' ') == s) return
        lines.addLast(SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()) + " " + s)
        while (lines.size > 120) lines.removeFirst()
    }

    @Synchronized fun dump() = lines.joinToString("\n").ifEmpty { "السجل فارغ" }
}
