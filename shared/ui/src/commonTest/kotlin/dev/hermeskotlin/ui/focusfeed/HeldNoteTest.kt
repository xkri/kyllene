package dev.hermeskotlin.ui.focusfeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HeldNoteTest {
    @Test
    fun saysWhatHoldsThePage() {
        val note = "seen=x-sheet/fixed/visible/auto/0.5/384x700 room=1200 held=body/static/hidden/auto/1/384x9000"
        assertEquals(note, heldNote("ff-held $note"))
    }

    @Test
    fun saysWhatWasDone() {
        assertEquals("did=pass seen=no", heldNote("ff-held did=pass seen=no"))
        assertEquals("did=free", heldNote("ff-held did=free id=sheet url=words"))
    }

    @Test
    fun leavesOtherLinesAlone() {
        assertNull(heldNote(null))
        assertNull(heldNote("Something failed at https://site.example/?q=words"))
    }

    @Test
    fun dropsAddressesAndText() {
        assertEquals("seen=no", heldNote("ff-held seen=no spot=https://site.example/?q=words Some text"))
        assertNull(heldNote("ff-held some text"))
    }
}
