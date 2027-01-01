package com.createsongs

import com.createsongs.smart.NepaliNormalizer
import com.createsongs.smart.repairOcr
import kotlin.test.Test
import kotlin.test.assertEquals

class CleanupTest {
    @Test
    fun nepaliSpellings() {
        val n = NepaliNormalizer()
        assertEquals("जीवित नदीमा बायाँतिर तपाईंलाई", n.line("जिवीत नदिमा वाँयातिर तपाइलाई"))
        assertEquals("जागृति प्रशंसा पवित्र", n.line("जागृती प्रसंसा पबित्र"))
    }

    @Test
    fun misreadChords() {
        assertEquals("C  G  D", repairOcr("C  6  D|"))
        assertEquals("4", repairOcr("4"))
        assertEquals("( G  D ) x2", repairOcr("( G  D ) x2"))
    }
}
