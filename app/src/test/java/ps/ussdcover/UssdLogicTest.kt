package ps.ussdcover

import org.junit.Assert.*
import org.junit.Test
import ps.ussdcover.UssdLogic.Btn

class UssdLogicTest {
    @Test fun arabicLabelsInEitherOrder() {
        val b = listOf(Btn("إلغاء", null), Btn("إرسال", null))
        assertEquals(1, UssdLogic.sendIndex(b)); assertEquals(0, UssdLogic.cancelIndex(b))
        assertEquals(0, UssdLogic.sendIndex(b.reversed()))
    }
    @Test fun fallsBackToSystemIds() {
        val b = listOf(Btn("x", "android:id/button2"), Btn("y", "android:id/button1"))
        assertEquals(1, UssdLogic.sendIndex(b)); assertEquals(0, UssdLogic.cancelIndex(b))
    }
    @Test fun neverPicksCancelAsSend() = assertEquals(-1, UssdLogic.sendIndex(listOf(Btn("إلغاء", "android:id/button1"))))
    @Test fun refusesToGuess() = assertEquals(-1, UssdLogic.sendIndex(listOf(Btn("a", null), Btn("b", null))))
    @Test fun secretPrompts() {
        assertTrue(UssdLogic.looksSecret("أدخل كلمة المرور")); assertTrue(UssdLogic.looksSecret("Enter PIN"))
        assertFalse(UssdLogic.looksSecret("تحويل 50 شيكل\n1- تأكيد"))
    }
    @Test fun buildsTransferCode() {
        assertEquals("*370*1*1*0599123456*50#", UssdLogic.transferCode("99123456", "50"))
        for ((p, a) in listOf("9912345" to "50", "991234567" to "50", "99123456" to "", "99123456" to "0", "99123456" to "05", "9912345#" to "5", "99123456" to "5*1"))
            assertNull("$p $a", UssdLogic.transferCode(p, a))
    }
    @Test fun pinPromptIsStrict() {
        assertTrue(UssdLogic.isPinPrompt("الرجاء إدخال الرقم السري")); assertTrue(UssdLogic.isPinPrompt("أدخل كلمة المرور:"))
        assertFalse(UssdLogic.isPinPrompt("رمز العملية 123\n1- تأكيد")); assertFalse(UssdLogic.isPinPrompt("تحويل 50 شيكل إلى محمد أحمد\n1- تأكيد"))
    }
}
