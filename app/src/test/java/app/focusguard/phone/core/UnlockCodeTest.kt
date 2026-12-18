package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.3: support unlock code. The app shows a request code; support answers with an unlock code. */
class UnlockCodeTest {
    private val secret = "test-secret-123"

    @Test fun requestCodeIsSixDigitsWithADash() {
        val r = UnlockCode.newRequest(java.util.Random(1))
        assertTrue(Regex("^\\d{3}-\\d{3}$").matches(r))
    }

    @Test fun answerIsSixDigitsAndFixedForARequest() {
        val a = UnlockCode.answer(secret, "482-913")!!
        assertTrue(Regex("^\\d{3}-\\d{3}$").matches(a))
        assertEquals(a, UnlockCode.answer(secret, "482913"))          // the dash doesn't matter
        assertNotEquals(a, UnlockCode.answer(secret, "482-914"))
        assertNotEquals(a, UnlockCode.answer("other", "482-913"))
    }

    @Test fun knownValueMatchesTheCodeMakerPage() {
        // The private code maker page (HMAC-SHA256 in the browser) must give the same answer.
        assertEquals("834-948", UnlockCode.answer("abc", "123-456"))
    }

    @Test fun checkAcceptsOnlyTheRightAnswer() {
        val a = UnlockCode.answer(secret, "111-222")!!
        assertTrue(UnlockCode.check(secret, "111-222", a))
        assertTrue(UnlockCode.check(secret, "111222", " ${a.replace("-", " ")} "))
        assertFalse(UnlockCode.check(secret, "111-223", a))
        assertFalse(UnlockCode.check(secret, "111-222", "000-000"))
        assertFalse(UnlockCode.check(secret, "111-222", ""))
    }

    @Test fun noSecretMeansNoCode() {
        assertNull(UnlockCode.answer("", "111-222"))
        assertFalse(UnlockCode.check("", "111-222", "000-000"))
        assertNull(UnlockCode.answer(secret, "12-34"))
    }
}
