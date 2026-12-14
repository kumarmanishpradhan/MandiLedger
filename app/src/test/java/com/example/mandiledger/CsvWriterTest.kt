package com.example.mandiledger

import com.example.mandiledger.export.csvWriter
import java.io.StringWriter
import org.junit.Assert.assertEquals
import org.junit.Test

class CsvWriterTest {
    @Test
    fun writesVersionedHeaderAndEscapesCsvFields() {
        val output = StringWriter()
        val csv = output.csvWriter()

        csv.versionedHeader("test", listOf("name", "note"))
        csv.row("Smith, Sons", "Said \"hello\"\nnext line")
        csv.flush()

        val lineSeparator = System.lineSeparator()
        assertEquals(
            "# MandiLedger test v1${lineSeparator}name,note${lineSeparator}" +
                "\"Smith, Sons\",\"Said \"\"hello\"\"\nnext line\"$lineSeparator",
            output.toString()
        )
    }

    @Test
    fun writesRequestedDatasetSchemaVersion() {
        val output = StringWriter()
        val csv = output.csvWriter()

        csv.versionedHeader("sales", listOf("total", "less"), version = 2)
        csv.flush()

        assertEquals(
            "# MandiLedger sales v2${System.lineSeparator()}total,less${System.lineSeparator()}",
            output.toString()
        )
    }
}
