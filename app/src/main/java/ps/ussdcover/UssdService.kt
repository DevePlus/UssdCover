package ps.ussdcover

import android.accessibilityservice.AccessibilityService
import android.app.ActivityOptions
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.PixelFormat
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import ps.ussdcover.PanelView.Action
import ps.ussdcover.PanelView.Field
import ps.ussdcover.PanelView.Screen

/**
 * Finds the system USSD dialog on any display and mirrors it to an overlay on the cover screen.
 * It relays only what the user taps. It never answers a prompt by itself and never stores input.
 */
class UssdService : AccessibilityService() {

    private class Dialog(
        val windowId: Int, val pkg: String, val text: String,
        val input: AccessibilityNodeInfo?, val inputLength: Int, val buttons: List<AccessibilityNodeInfo>,
    ) {
        val specs = buttons.map { UssdLogic.Btn(it.text?.toString() ?: it.contentDescription?.toString() ?: "", it.viewIdResourceName) }
        fun sameAs(o: Dialog?) = o != null && windowId == o.windowId && text == o.text && (input == null) == (o.input == null) && specs.size == o.specs.size
    }

    private val ui = Handler(Looper.getMainLooper())
    private val learned = mutableSetOf<String>()
    private var overlay: PanelView? = null
    /** What the running session wants on screen; null when idle. */
    var screen: Screen? = null
        private set
    private var transfer = false            // session began from the transfer form
    private var pinSent = false             // saved PIN is used at most once per session
    private var launched = false
    private var preparing = false           // nothing dialled yet: do not mirror what is on screen
    private var overlayWindow: WindowManager? = null
    private var shown: Dialog? = null       // dialog currently mirrored
    private var answered: Dialog? = null    // dialog already replied to; ignored until it changes
    private var answeredAt = 0L
    private var learnUntil = 0L
    private var pollUntil = 0L
    private var lastEventText = ""
    private var rejected = ""
    private var progress = false            // a phone window with a message but no buttons is on screen
    private var dismissed: Dialog? = null   // user hid the panel for this one

    private fun now() = SystemClock.elapsedRealtime()

    override fun onServiceConnected() {
        instance = this
        Diag.log("connected; ${Displays.describe(this)}")
        MainActivity.visible?.serviceReady()
        startPolling() // a dialog may already be open
    }

    override fun onUnbind(intent: Intent?): Boolean { stopSession(); instance = null; return super.onUnbind(intent) }
    override fun onDestroy() { stopSession(); instance = null; super.onDestroy() }
    override fun onInterrupt() {}

    /**
     * Order matters: both displays on, then leftovers closed, then dial. One UI reuses an open dialog for the
     * next reply, so an old one must be gone before anything on screen can be trusted as the new prompt.
     */
    fun startCall(activity: MainActivity, isTransfer: Boolean, dial: () -> String?, onError: (String) -> Unit) {
        stopSession()
        preparing = true
        showWaiting("جارٍ تنفيذ الرمز…")
        val began = now()
        var closing = 0
        var asked = 0L
        fun step() {
            if (!Displays.innerOn(this)) {
                if (now() - began > 5_000) {
                    Diag.log("not dialling, inner display is off; ${Displays.describe(this)}")
                    stopSession()
                    return onError("لم تعمل الشاشة الداخلية ولم يتم الاتصال. حاول مجدداً أو افتح الهاتف قليلاً")
                }
                if (now() - asked > 1_000) { asked = now(); DualScreen.start(activity) }
                ui.postDelayed(::step, 250)
                return
            }
            val old = findDialog()
            if (old != null) {
                if (closing++ >= 8) { stopSession(); return onError("توجد نافذة USSD قديمة لم تُغلق. حاول مجدداً") }
                val i = UssdLogic.cancelIndex(old.specs).let { if (it >= 0) it else old.buttons.lastIndex }
                Diag.log("closing old dialog input=${old.input != null} ok=${old.buttons[i].performAction(AccessibilityNodeInfo.ACTION_CLICK)}")
                ui.postDelayed(::step, 500)
                return
            }
            preparing = false
            transfer = isTransfer
            learnUntil = now() + 90_000
            Diag.log("dialling; ${Displays.describe(this)}")
            val error = dial()
            if (error != null) { stopSession(); onError(error) } else startPolling()
        }
        // Give the inner display a moment to lay out its windows before looking for leftovers.
        DualScreen.start(activity); asked = now()
        ui.postDelayed(::step, 1_000)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return
        val known = isPhone(pkg)
        if (!known && now() > learnUntil) return // other apps' events are dropped unread
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            Diag.log("event $pkg ${event.className} display=${event.displayId}")
            if (known && event.className?.contains("Dialog") == true) lastEventText = event.text.joinToString("\n")
        }
        if (known || event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) startPolling()
    }

    private fun isPhone(pkg: String) =
        pkg in UssdLogic.PHONE_PACKAGES || pkg in learned || (BuildConfig.DEBUG && pkg == "ps.mockussd")

    // ---- polling: only while a USSD session is plausible ----

    private val poll = object : Runnable {
        override fun run() {
            tick()
            if (now() < pollUntil) ui.postDelayed(this, 300)
            else if (shown == null) { hide() }
        }
    }

    private fun startPolling() {
        // Carrier replies can be slow after we dial or answer, so those get the long window.
        val span = if (screen != null || now() < learnUntil) 60_000L else 4_000L
        pollUntil = maxOf(pollUntil, now() + span)
        ui.removeCallbacks(poll)
        ui.postDelayed(poll, 60)
    }

    private fun tick() {
        if (preparing) return
        val d = findDialog()
        if (d == null) {
            answered = null; dismissed = null
            if (shown != null) { // closed by the carrier or by the system
                shown = null
                showWaiting("بانتظار الشبكة…")
                pollUntil = now() + 20_000
            } else if (progress) {
                lastEventText = "" // the system's own "USSD code running" window: readable, nothing to answer
            } else if (lastEventText.isNotEmpty()) {
                // The dialog announced itself but its content is unreachable: the inner display may be asleep.
                reachInner()
                showWaiting("$lastEventText\n\n(جارٍ الوصول إلى النافذة…)")
            }
            return
        }
        lastEventText = ""
        pollUntil = maxOf(pollUntil, now() + 60_000)
        if (d.sameAs(dismissed)) return
        if (d.sameAs(shown)) return
        val a = answered
        if (a != null && d.sameAs(a)) {
            // Same window, same text: still closing, unless its field was emptied for a new attempt.
            val reset = d.input != null && d.inputLength == 0 && now() - answeredAt > 1_500
            if (!reset && now() - answeredAt < 15_000) return
            present(d, if (reset) "" else "تنبيه: لم تتغير النافذة، وقد يكون ردك وصل. تأكد قبل الإعادة.\n")
            return
        }
        present(d, "")
    }

    private fun findDialog(): Dialog? {
        val all = windowsOnAllDisplays
        val seen = mutableListOf<String>()
        progress = false
        for (i in 0 until all.size()) for (w in all.valueAt(i)) {
            val root = w.root
            if (root == null) { seen += "d${all.keyAt(i)}:type${w.type}:noRoot"; continue }
            val pkg = root.packageName?.toString() ?: continue
            if (pkg == packageName) continue
            val known = isPhone(pkg)
            if (!known && (now() > learnUntil || !mayLearn(pkg))) { seen += "d${all.keyAt(i)}:type${w.type}:other"; continue }
            val d = parse(root, w.id, pkg)
            if (d == null) { seen += "d${all.keyAt(i)}:$pkg:$rejected"; continue }
            if (!known) { learned += pkg; Diag.log("learned $pkg") }
            return d
        }
        // Package names and node counts of phone windows only; never their text.
        if (screen != null || lastEventText.isNotEmpty()) Diag.log("no dialog; displays=${all.size()} $seen")
        return null
    }

    /** Only preinstalled apps other than the launcher/system UI/settings can be adopted as the USSD host. */
    private fun mayLearn(pkg: String): Boolean {
        if (listOf("systemui", "launcher", "settings", "inputmethod", "honeyboard").any { it in pkg }) return false
        return runCatching { packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0 }.getOrDefault(false)
    }

    private fun parse(root: AccessibilityNodeInfo, windowId: Int, pkg: String): Dialog? {
        val texts = mutableListOf<String>()
        val buttons = mutableListOf<AccessibilityNodeInfo>()
        var input: AccessibilityNodeInfo? = null
        var hasMessage = false
        var count = 0
        fun walk(n: AccessibilityNodeInfo) {
            if (++count > 80) return
            val cls = n.className?.toString() ?: ""
            val id = n.viewIdResourceName
            when {
                n.isEditable || cls.endsWith("EditText") -> { input = input ?: n; return }
                cls.endsWith("Button") || id?.startsWith("android:id/button") == true && n.isClickable -> { buttons += n; return }
                !n.text.isNullOrBlank() -> { texts += n.text.toString().trim(); if (id == "android:id/message") hasMessage = true }
            }
            for (i in 0 until n.childCount) n.getChild(i)?.let(::walk)
        }
        walk(root)
        // A USSD dialog is small, and has a message or a reply field plus at least one button.
        if (count > 80 || buttons.isEmpty() || buttons.size > 3 || (input == null && !hasMessage)) {
            if (hasMessage && buttons.isEmpty()) progress = true
            rejected = "nodes=$count,buttons=${buttons.size},input=${input != null},msg=$hasMessage"
            return null
        }
        val len = input?.let { if (it.isShowingHintText) 0 else it.text?.length ?: 0 } ?: 0
        return Dialog(windowId, pkg, texts.joinToString("\n"), input, len, buttons)
    }

    // ---- user actions ----

    private fun present(d: Dialog, notice: String) {
        shown = d; answered = null; dismissed = null
        Diag.log("dialog pkg=${d.pkg} input=${d.input != null} buttons=${d.specs.map { it.id }} secret=${UssdLogic.looksSecret(d.text)}")
        val send = UssdLogic.sendIndex(d.specs)
        val cancel = UssdLogic.cancelIndex(d.specs)
        val canReply = d.input != null && send >= 0
        if (canReply && transfer && !pinSent && UssdLogic.isPinPrompt(d.text)) {
            val pin = PinStore.load(this)
            if (pin != null) {
                pinSent = true // a second PIN prompt means it was rejected: never retry by ourselves
                return reply(d, send, pin, "جارٍ إدخال كلمة المرور…")
            }
        }
        val hideAction = Action("إخفاء") { dismissed = d; shown = null; hide() }
        val cancelAction = if (cancel >= 0) Action("إلغاء", PanelView.RED) { press(d, cancel) } else null
        if (canReply && pinSent && !UssdLogic.isPinPrompt(d.text)) {
            // Name and amount as the carrier sent them. "1" goes out only on this tap.
            display(Screen(notice + d.text, emptyList(), listOfNotNull(
                Action("تأكيد (1)", PanelView.GREEN) { reply(d, send, "1", "جارٍ التأكيد…") },
                cancelAction,
                Action("رد آخر") { manual(d, send, notice, cancelAction, hideAction) },
            )))
        } else if (canReply) manual(d, send, notice, cancelAction, hideAction)
        else display(Screen(notice + d.text, emptyList(), d.specs.mapIndexed { i, b ->
            Action(b.label.ifEmpty { "${i + 1}" }, if (i == cancel) PanelView.RED else PanelView.GREEN) { press(d, i) }
        } + hideAction))
    }

    private fun manual(d: Dialog, send: Int, notice: String, cancel: Action?, hide: Action) = display(Screen(
        notice + d.text, listOf(Field(secret = UssdLogic.looksSecret(d.text))),
        listOfNotNull(Action("إرسال", PanelView.GREEN) { reply(d, send, it[0], "جارٍ الإرسال…") }, cancel, hide),
    ))

    private fun reply(d: Dialog, send: Int, value: String, status: String) {
        val field = d.input ?: return
        if (value.isEmpty() || shown !== d) return
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        if (!field.refresh() || !field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return fail("setText refused")
        shown = null; answered = d; answeredAt = now()
        showWaiting(status)
        // The system enables its send button only after it sees text. Verify the field, then press once.
        ui.postDelayed({
            val ok = field.refresh() && field.text?.length == value.length
            val button = d.buttons[send]
            if (!ok || !button.refresh() || !button.isEnabled || !button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) fail("send not pressed, fieldOk=$ok")
            else { Diag.log("reply sent"); answeredAt = now(); startPolling() }
        }, 200)
    }

    private fun press(d: Dialog, index: Int) {
        if (shown !== d) return
        shown = null; answered = d; answeredAt = now()
        val ok = d.buttons[index].performAction(AccessibilityNodeInfo.ACTION_CLICK)
        Diag.log("button $index pressed ok=$ok")
        hide()
        // Stay alert briefly in case the button leads to another dialog.
        pollUntil = now() + 5_000
        startPolling()
    }

    private fun fail(why: String) {
        Diag.log("FAILED $why; ${Displays.describe(this)}")
        shown = null; answered = null
        findDialog()?.let { present(it, "لم يُرسل الرد، حاول مرة أخرى.\n") } ?: showWaiting("تعذر الوصول إلى نافذة USSD. لم يُرسل شيء.")
        startPolling()
    }

    fun stopSession() {
        ui.removeCallbacksAndMessages(null)
        shown = null; answered = null; dismissed = null; lastEventText = ""; transfer = false; pinSent = false; launched = false; preparing = false; reached = false; learnUntil = 0; pollUntil = 0
        hide()
    }

    // ---- overlay ----

    private fun showWaiting(text: String) = display(Screen(text, emptyList(), listOf(Action("إخفاء") { stopSession() })))

    /**
     * Prefers our own window. One UI hides the Flip 4 cover screen from accessibility services, so an
     * overlay there is refused; when that happens the app itself is opened on the cover screen instead.
     */
    private fun display(s: Screen) {
        screen = s
        val activity = MainActivity.visible
        if (activity != null) { removeOverlay(); activity.render(); return }
        val view = overlay ?: runCatching { addOverlay() }
            .onFailure { Diag.log("overlay refused: ${it.javaClass.simpleName}"); openOnCover() }.getOrNull()
        view?.show(s)
    }

    private fun openOnCover() {
        if (launched) return
        launched = true
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(Displays.cover(this).displayId)
        runCatching { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options.toBundle()) }
            .onFailure { Diag.log("open on cover refused: ${it.javaClass.simpleName}") }
    }

    private fun addOverlay(): PanelView {
        val display = Displays.cover(this)
        val context = createDisplayContext(display)
        val wm = context.getSystemService(WindowManager::class.java)
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or // keep focus on the real dialog
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (!BuildConfig.DEBUG) flags = flags or WindowManager.LayoutParams.FLAG_SECURE
        val lp = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.OPAQUE)
        lp.title = "UssdCover"
        val view = PanelView(context)
        wm.addView(view, lp)
        Diag.log("overlay on display ${display.displayId}")
        overlay = view; overlayWindow = wm
        return view
    }

    private var reached = false

    /** The dialog announced itself but cannot be read: the inner display is off, so ask for both. */
    private fun reachInner() {
        if (reached) return
        reached = true
        Diag.log("content unreachable; ${Displays.describe(this)}")
        MainActivity.visible?.let(DualScreen::start)
    }

    private fun removeOverlay() {
        overlay?.let { v -> runCatching { overlayWindow?.removeViewImmediate(v) } }
        overlay = null; overlayWindow = null
    }

    private fun hide() {
        val had = screen != null
        screen = null
        DualScreen.stop()
        removeOverlay()
        if (had) MainActivity.visible?.render()
    }

    /** The app window came to the front: move a running session into it. */
    fun attach() = removeOverlay()

    /** The app window went away mid-session: fall back so the prompt is not lost. */
    fun detach() { screen?.let(::display) }

    companion object {
        @Volatile var instance: UssdService? = null
            private set
    }
}
