package com.example.mandiledger.export

import java.io.BufferedWriter
import java.io.Writer

internal class CsvWriter(
    private val writer: BufferedWriter
) {
    fun versionedHeader(dataset: String, columns: List<String>, version: Int = 1) {
        require(version > 0) { "CSV schema version must be positive." }
        row("# MandiLedger $dataset v$version")
        row(columns)
    }

    fun row(vararg values: Any?) = row(values.toList())

    fun row(values: List<Any?>) {
        writer.append(values.joinToString(",") { it.toCsvField() })
        writer.newLine()
    }

    fun flush() = writer.flush()
}

private fun Any?.toCsvField(): String {
    if (this == null) return ""
    val value = toString()
    return if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
        "\"${value.replace("\"", "\"\"")}\""
    } else {
        value
    }
}

internal fun Writer.csvWriter(): CsvWriter = CsvWriter(buffered())
