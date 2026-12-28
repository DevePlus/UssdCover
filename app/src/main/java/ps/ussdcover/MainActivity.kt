package ps.ussdcover

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowInsets
import android.view.WindowManager
import ps.ussdcover.PanelView.Action
import ps.ussdcover.PanelView.Field
import ps.ussdcover.PanelView.Screen

/** Transfer form and settings. While a USSD session runs, it shows whatever [UssdService] asks for. */
class MainActivity : Activity() {
    private lateinit var panel: PanelView
    private lateinit var frame: SteadyLayout
    private var inSession = false
    private val prefs by lazy { getSharedPreferences("codes", Context.MODE_PRIVATE) }
    private var sim: Int
        get() = prefs.getInt("sim", 0)
        set(v) = prefs.edit().putInt("sim", v).apply()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        panel = PanelView(this)
        frame = SteadyLayout(this, panel)
        frame.setOnApplyWindowInsetsListener { v, insets ->
            val i = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            insets
        }
        setContentView(frame)
        DualScreen.prepare()
        Diag.log("app opened on display ${display?.displayId}")
        home()
        if (Consent.given(this)) askPhonePermission()
    }

    override fun onStart() {
        super.onStart()
        visible = this
        ui.removeCallbacks(steady); steady.run()
        UssdService.instance?.attach()
        if (UssdService.instance?.screen != null) DualScreen.start(this)
        if (inSession || UssdService.instance?.screen != null) render()
    }

    private fun askPhonePermission() {
        if (!Dialer.canDial(this)) requestPermissions(
            arrayOf(android.Manifest.permission.CALL_PHONE, android.Manifest.permission.READ_PHONE_STATE), 1)
    }

    /** Prominent disclosure: shown before anything else, and again until it is accepted. */
    private fun disclosure(): Unit = panel.show(Screen(getString(R.string.disclosure), emptyList(), listOf(
        Action("أوافق Agree", PanelView.GREEN) { Consent.accept(this); home(); askPhonePermission() },
        Action("لا أوافق Decline") { declined() },
    )))

    private fun declined(): Unit = panel.show(Screen(getString(R.string.declined), emptyList(), listOf(
        Action("مراجعة Review", PanelView.GREEN) { disclosure() },
        Action("خروج Exit") { finish() },
    )))

    override fun onResume() { super.onResume(); if (needsService) home() }

    override fun onStop() {
        if (visible === this) visible = null
        ui.removeCallbacks(steady)
        if (!isChangingConfigurations) UssdService.instance?.detach()
        super.onStop()
    }

    private var needsService = false

    /** The service can connect after the window is already open. */
    fun serviceReady() { if (needsService) home() }

    /** Called by the service whenever the session's screen changes or ends. */
    fun render() {
        val s = UssdService.instance?.screen
        if (s != null) { inSession = true; panel.show(s) }
        else if (inSession) { inSession = false; home(); releaseAt = SystemClock.elapsedRealtime() + 2_000 }
    }

    /**
     * Turning both screens on also turns the cover display. Lock the orientation the payment began with, and
     * if the system turns the display regardless, turn our content back. Polled because a 180 degree turn
     * raises no configuration change.
     */
    private val steady = object : Runnable {
        override fun run() {
            if (releaseAt != 0L && SystemClock.elapsedRealtime() > releaseAt) { releaseAt = 0; startRotation = -1 }
            val now = display?.rotation ?: 0
            if (now != lastRotation) { Diag.log("cover rotation=$now start=$startRotation"); lastRotation = now }
            val wanted = if (startRotation < 0) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_LOCKED
            if (requestedOrientation != wanted) requestedOrientation = wanted
            frame.systemTurns = if (startRotation < 0) 0 else (now - startRotation + 4) % 4
            ui.postDelayed(this, if (startRotation < 0) 500 else 100)
        }
    }

    private fun simAction(redraw: () -> Unit): Action? {
        val n = Dialer.sims(this).size
        return if (n < 2) null else Action("SIM${sim % n + 1}") { sim = (sim + 1) % n; redraw() }
    }

    private fun home(notice: String = "", phone: String = "", amount: String = "") {
        if (!Consent.given(this)) { needsService = false; return disclosure() }
        needsService = UssdService.instance == null
        if (needsService) return panel.show(Screen(
            "فعّل خدمة «${getString(R.string.app_name)}» من إعدادات إمكانية الوصول.", emptyList(), listOf(
                Action("فتح الإعدادات", PanelView.GREEN) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                Action("تحديث") { home() })))
        val note = notice.ifEmpty { if (PinStore.has(this)) "تحويل" else "احفظ كلمة المرور" }
        panel.show(Screen(note, listOf(
            Field("جوال", "05", 8, initial = phone), Field("المبلغ", max = 6, initial = amount),
        ), listOfNotNull(
            Action("دفع", PanelView.GREEN) { (p, a) ->
                val code = UssdLogic.transferCode(p, a)
                if (code == null) home(if (p.length != 8) "رقم الجوال ناقص" else "المبلغ غير صحيح", p, a) else call(code, true)
            },
            simAction { val (p, a) = panel.inputs; home(notice, p, a) },
            Action("المزيد") { more() },
        )))
    }

    private fun more(): Unit = panel.show(Screen("", emptyList(), listOf(Action("رجوع") { home() }), listOfNotNull(
        Action(if (PinStore.has(this)) "تغيير كلمة المرور" else "حفظ كلمة المرور") { editPin() },
        if (PinStore.has(this)) Action("حذف كلمة المرور") { PinStore.clear(this); more() } else null,
        Action("طلب رمز آخر") { dialPad() },
        Action("سحب الموافقة") { withdraw() },
        Action("سياسة الخصوصية") { privacy() },
        Action("سجل التشخيص") { panel.show(Screen(Diag.dump(), emptyList(), listOf(Action("رجوع") { more() }))) },
    )))

    private fun privacy(): Unit = panel.show(Screen(getString(R.string.privacy), emptyList(), listOf(
        Action("فتح الرابط Open", PanelView.GREEN) {
            // The browser does the download; this app has no internet permission.
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(getString(R.string.privacy_url)))) }
        },
        Action("رجوع") { more() },
    )))

    private fun withdraw() {
        PinStore.clear(this)
        Consent.withdraw(this)
        UssdService.instance?.disableSelf()
        declined()
    }

    private fun editPin(): Unit = panel.show(Screen("كلمة مرور الدفع، تُحفظ مشفّرة على هذا الهاتف فقط", listOf(Field(secret = true, max = 12)), listOf(
        Action("حفظ", PanelView.GREEN) { (pin) -> if (pin.isNotEmpty()) { PinStore.save(this, pin); home("تم حفظ كلمة المرور") } },
        Action("رجوع") { more() },
    )))

    private fun saved() = prefs.getString("list", "")!!.split('\n').filter { it.isNotEmpty() }
    private fun save(codes: List<String>) = prefs.edit().putString("list", codes.take(12).joinToString("\n")).apply()

    private fun dialPad(keep: String = "", notice: String = "") {
        panel.show(Screen(notice, listOf(Field(initial = keep)), listOfNotNull(
            Action("اتصال", PanelView.GREEN) { (code) -> if (code.isNotEmpty()) call(code, false) },
            simAction { dialPad(panel.inputs[0]) },
            Action("حفظ") { (code) -> if (code.isNotEmpty()) save(listOf(code) + (saved() - code)); dialPad(code) },
            Action("رجوع") { home() },
        ), saved().map { code ->
            Action(code, onLongClick = { save(saved() - code); dialPad(notice = "حُذف $code") }) { panel.setInput(0, code) }
        }))
    }

    private fun call(code: String, transfer: Boolean) {
        val service = UssdService.instance ?: return home()
        releaseAt = 0; startRotation = display?.rotation ?: 0
        ui.removeCallbacks(steady); steady.run()
        service.startCall(this, transfer, { if (BuildConfig.DEBUG && mock(code)) null else Dialer.dial(this, code, sim) }) {
            inSession = false; releaseAt = SystemClock.elapsedRealtime() + 2_000; home(it)
        }
    }

    /** Debug builds talk to the fake carrier app when it is installed, never to a real network. */
    private fun mock(code: String) = runCatching {
        startActivity(Intent().setClassName("ps.mockussd", "ps.mockussd.MockActivity").putExtra("code", code)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), ActivityOptions.makeBasic().setLaunchDisplayId(0).toBundle())
    }.isSuccess

    private val ui = Handler(Looper.getMainLooper())

    companion object {
        // Kept outside the instance: the window can be recreated in the middle of a session.
        private var startRotation = -1
        private var lastRotation = -1
        private var releaseAt = 0L

        @Volatile var visible: MainActivity? = null
            private set
    }
}
