package com.filmritual.camera

import java.io.ByteArrayInputStream
import org.junit.Assert.*
import org.junit.Test

class ImportReadBudgetTest {
    @Test(expected = ImportLimitException::class)
    fun discardedArchiveEntryStillHasAnEntryLimit() {
        val entry = BudgetedLutInput(ByteArrayInputStream(ByteArray(50)), 24, ImportReadBudget(512))
        val buffer = ByteArray(8)
        while (entry.read(buffer) != -1) Unit
    }
    @Test(expected = ImportLimitException::class)
    fun totalBudgetCarriesAcrossEntries() {
        val budget = ImportReadBudget(32)
        repeat(2) {
            val entry = BudgetedLutInput(ByteArrayInputStream(ByteArray(20)), 24, budget)
            while (entry.read() != -1) Unit
        }
    }
    @Test fun closingAnEntryDoesNotCloseTheArchiveAndEofIsNotCounted() {
        val budget = ImportReadBudget(32)
        val input = ByteArrayInputStream(byteArrayOf(1, 2))
        val entry = BudgetedLutInput(input, 24, budget)
        assertEquals(1, entry.read())
        entry.close()
        assertEquals(2, entry.read())
        assertEquals(-1, entry.read())
        assertEquals(2L, budget.consumed)
    }
}
