package ps.mockussd

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.EditText

/** Imitates the carrier flow PIN -> confirm -> result with system-style AlertDialogs. Test only. */
class MockActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.i("MockUssd", "dialled ${intent.getStringExtra("code")}")
        @Suppress("DEPRECATION") val progress = android.app.ProgressDialog.show(this, null, "USSD code running…")
        ui.postDelayed({ progress.dismiss(); askPin("أدخل كلمة المرور:") }, 2000)
    }

    private fun askPin(message: String): Unit = ask(message) { pin ->
        if (pin != "1234") askPin("أدخل كلمة المرور:") // same text again, like a real wrong-PIN retry
        else ask("تحويل 50 شيكل إلى محمد أحمد\n1- تأكيد\n2- إلغاء") { choice ->
            show(if (choice == "1") "تمت العملية بنجاح" else "تم إلغاء العملية")
        }
    }

    private fun ask(message: String, reply: (String) -> Unit) {
        val input = EditText(this)
        AlertDialog.Builder(this).setMessage(message).setView(input).setCancelable(false)
            .setPositiveButton("إرسال") { _, _ ->
                Log.i("MockUssd", "reply length=${input.text.length} value=${input.text}")
                ui.postDelayed({ reply(input.text.toString()) }, 1500)
            }
            .setNegativeButton("إلغاء") { _, _ -> Log.i("MockUssd", "cancelled"); finish() }
            .show()
    }

    private fun show(message: String) {
        AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton("موافق") { _, _ -> Log.i("MockUssd", "dismissed: $message"); finish() }.show()
    }
}
