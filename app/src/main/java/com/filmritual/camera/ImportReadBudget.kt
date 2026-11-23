package com.filmritual.camera

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

class ImportLimitException(message: String) : IOException(message)

class ImportReadBudget(private val maximum: Long) {
    var consumed: Long = 0
        private set
    fun record(count: Int) {
        consumed += count
        if (consumed > maximum) throw ImportLimitException("Import exceeds total decompressed byte limit")
    }
}

/** Counts decompressed bytes, including skipped ZIP entries. The archive owns the underlying stream. */
class BudgetedLutInput(input: InputStream, private val maximum: Long, private val budget: ImportReadBudget) : FilterInputStream(input) {
    private var consumed = 0L
    private fun record(count: Int) {
        if (count <= 0) return
        consumed += count
        budget.record(count)
        if (consumed > maximum) throw ImportLimitException("ZIP/file entry exceeds 24 MB")
    }
    override fun read(): Int = super.read().also { if (it >= 0) record(1) }
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        super.read(buffer, offset, minOf(length, 16384)).also(::record)
    override fun close() = Unit
}
