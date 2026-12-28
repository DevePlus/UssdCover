package ps.ussdcover

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.Display
import java.lang.ref.WeakReference
import java.lang.reflect.Proxy

/**
 * With the phone folded, One UI switches the inner display off and hides its windows from accessibility
 * services, so the USSD dialog cannot be answered. Samsung's androidx.window.extensions library can keep
 * both displays on (device state DUAL) while our app is in front. Reflection avoids an extra dependency.
 */
object DualScreen {
    private const val AVAILABLE = 2
    private val ui = Handler(Looper.getMainLooper())
    private var status = -1
    private var listening = false
    private var active = false
    var ending = false
        private set
    private var owner: Any? = null                          // library instance holding the session
    private var waiting: WeakReference<Activity>? = null    // payment running without both screens yet

    private val area: Any? by lazy {
        runCatching {
            val ext = Class.forName("androidx.window.extensions.WindowExtensionsProvider").getMethod("getWindowExtensions").invoke(null)!!
            ext.javaClass.getMethod("getWindowAreaComponent").invoke(ext)
        }.onFailure { Diag.log("dual: no extension (${it.javaClass.simpleName})") }.getOrNull()
    }

    private fun consumer(type: Class<*>, onValue: (Any?) -> Unit): Any =
        Proxy.newProxyInstance(type.classLoader ?: javaClass.classLoader, arrayOf(type)) { self, method, args ->
            when (method.name) {
                "accept" -> { onValue(args?.get(0)); null }
                "hashCode" -> System.identityHashCode(self)
                "equals" -> self === args?.get(0)
                else -> "consumer"
            }
        }

    /** Registers for availability early, because the library reports it asynchronously. */
    fun prepare() {
        val a = area ?: return
        if (listening) return
        listening = true
        runCatching {
            val m = a.javaClass.methods.first { it.name == "addRearDisplayPresentationStatusListener" && it.parameterTypes.size == 1 }
            m.invoke(a, consumer(m.parameterTypes[0]) { v ->
                status = v as? Int ?: runCatching { v!!.javaClass.getMethod("getWindowAreaStatus").invoke(v) as Int }.getOrDefault(-1)
                Diag.log("dual: status=$status")
                // Opening the phone slightly makes the mode available even if it was refused while folded.
                if (status == AVAILABLE && !active) waiting?.get()?.let { request(a, it) }
            })
        }.onFailure { Diag.log("dual: listener failed ${it.cause ?: it}") }
    }

    fun start(activity: Activity) {
        val a = area ?: return
        if (active) return
        waiting = WeakReference(activity)
        if (status == AVAILABLE) { request(a, activity); return }
        // The library declines on its own while folded, although the system allows this state to the app in
        // front. A new instance has not cached the fold yet, so the request reaches the system, which decides.
        val fresh = runCatching {
            a.javaClass.constructors.first { it.parameterTypes.contentEquals(arrayOf(Context::class.java)) }
                .newInstance(activity.applicationContext)
        }.onFailure { Diag.log("dual: no new instance ${it.cause ?: it}; ctors=${a.javaClass.constructors.map { c -> c.parameterTypes.map { t -> t.simpleName } }}") }.getOrNull()
        if (fresh != null) request(fresh, activity)
    }

    private fun request(target: Any, activity: Activity, attempt: Int = 0) {
        active = true; owner = target
        val error = runCatching {
            val m = target.javaClass.methods.first { it.name == "startRearDisplayPresentationSession" && it.parameterTypes.size == 2 }
            m.invoke(target, activity, consumer(m.parameterTypes[1]) { v ->
                Diag.log("dual: session=$v")
                if (v == 0 && owner === target) { active = false; owner = null; BlankActivity.close() }
            })
        }.exceptionOrNull() ?: return
        if (error.cause is SecurityException && attempt < 5) {
            activity.display?.let { open(activity, activity.javaClass, it.displayId) }
            ui.postDelayed({ if (owner === target && waiting != null) request(target, activity, attempt + 1) }, 400)
        } else { active = false; owner = null; Diag.log("dual: start failed ${error.cause ?: error}") }
    }

    fun stop() {
        val activity = waiting?.get()
        waiting = null
        val target = owner ?: return
        active = false; owner = null; ending = true
        end(target, activity, 0)
    }

    private fun end(target: Any, activity: Activity?, attempt: Int) {
        val error = runCatching { target.javaClass.getMethod("endRearDisplayPresentationSession").invoke(target) }.exceptionOrNull()
        if (error == null) { ending = false; Diag.log("dual: ended after $attempt retries"); BlankActivity.close() }
        else if (error.cause is SecurityException && attempt < 5 && activity != null) {
            open(activity, BlankActivity::class.java, Display.DEFAULT_DISPLAY)
            ui.postDelayed({ end(target, activity, attempt + 1) }, 400)
        } else { ending = false; Diag.log("dual: stop failed ${error.cause ?: error}"); BlankActivity.close() }
    }

    /** The system accepts these calls only from the app in front, and the inner launcher can briefly take that place. */
    private fun open(activity: Activity, page: Class<*>, displayId: Int) {
        runCatching {
            activity.startActivity(Intent(activity, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
        }.onFailure { Diag.log("dual: open ${page.simpleName} ${it.javaClass.simpleName}") }
    }
}
