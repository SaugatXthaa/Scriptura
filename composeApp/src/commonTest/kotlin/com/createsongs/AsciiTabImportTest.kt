package com.createsongs

import com.createsongs.smart.findTabs
import kotlin.test.Test
import kotlin.test.assertEquals

class AsciiTabImportTest {
    @Test
    fun repeatBarAndTrailingTextKeepTheSystem() {
        val lines = listOf(
            "-----|-----|",
            "-----|-----|",
            "-----|--%--|",
            "-----|-----|",
            "-4-5-|-----|",
            "-2-3-|-----|   pm  pm",
        )
        val tab = findTabs(lines).single().tab
        assertEquals(6, tab.columns.first().cells.size)
        assertEquals(8, tab.columns.sumOf { c -> c.cells.count { it != null } })
    }
}
