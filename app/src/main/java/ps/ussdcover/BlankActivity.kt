package ps.ussdcover

import android.app.Activity
import android.os.Bundle
import android.view.View
import java.lang.ref.WeakReference

/**
 * Black page opened on the inner display for a moment when a session ends. The system lets only the app in
 * front give up dual-screen mode, and by then the inner launcher holds that place. Opening this during a
 * session would cancel the mode at once, so it must stay limited to the end.
 */
class BlankActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(View(this).apply { setBackgroundColor(android.graphics.Color.BLACK) })
        current = WeakReference(this)
        if (!DualScreen.ending) finish()
    }

    companion object {
        private var current: WeakReference<BlankActivity>? = null
        fun close() { current?.get()?.finishAndRemoveTask(); current = null }
    }
}
