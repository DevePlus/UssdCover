package ps.ussdcover

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display

object Displays {
    private const val SAMSUNG_BUILTIN = "com.samsung.android.hardware.display.category.BUILTIN"

    /** The cover screen, or the default display on phones that have only one. */
    fun cover(context: Context): Display {
        val dm = context.getSystemService(DisplayManager::class.java)
        val candidates = dm.getDisplays(SAMSUNG_BUILTIN).toList() + dm.displays
        return candidates.firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }
            ?: dm.getDisplay(Display.DEFAULT_DISPLAY)
    }

    fun innerOn(context: Context) =
        context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.state == Display.STATE_ON

    fun describe(context: Context) = context.getSystemService(DisplayManager::class.java)
        .let { (it.displays.toList() + it.getDisplays(SAMSUNG_BUILTIN)).distinctBy { d -> d.displayId } }
        .joinToString { "display ${it.displayId} state=${it.state} ${it.mode.physicalWidth}x${it.mode.physicalHeight}" }
}
