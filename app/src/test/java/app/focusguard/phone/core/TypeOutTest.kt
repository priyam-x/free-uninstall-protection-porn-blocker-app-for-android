package app.focusguard.phone.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TypeOutTest {
    @Test fun hundredAndFiftyMixedCharacters() {
        repeat(200) {
            val t = TypeOut.newText()
            assertEquals(150, t.sumOf { it.length })
            for (line in t) {
                assertTrue(line.any { it in 'A'..'Z' }); assertTrue(line.any { it in 'a'..'z' })
                assertTrue(line.any { it in '0'..'9' }); assertTrue(line.any { !it.isLetterOrDigit() })
                assertTrue(line.all { it in '!'..'~' })
            }
        }
    }

    @Test fun newTextEveryTime() = assertNotEquals(TypeOut.newText(), TypeOut.newText())

    @Test fun findsTheFirstWrongPlace() {
        assertEquals(0, TypeOut.firstWrong("aB3#", "aB3#"))
        assertEquals(2, TypeOut.firstWrong("aB3#", "ab3#"))      // capitals count
        assertEquals(4, TypeOut.firstWrong("aB3#", "aB3"))       // one missing
        assertEquals(5, TypeOut.firstWrong("aB3#", "aB3#x"))     // one too many
        assertEquals(1, TypeOut.firstWrong("aB3#", ""))
    }

    @Test fun pasteIsMoreThanOneCharacterAtOnce() {
        assertFalse(TypeOut.isPaste("ab", "abc"))
        assertFalse(TypeOut.isPaste("abc", "ab"))
        assertTrue(TypeOut.isPaste("", "aB3#"))
        assertTrue(TypeOut.isPaste("a", "abc"))
    }
}
