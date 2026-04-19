package com.fieldexplorer.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.io.path.createTempFile
import kotlin.io.path.writeText

class FileDatasetRepositoryTest {
    @Test
    fun `parseBlockOptionsFromCsv extracts unique sorted block values`() {
        val csvFile = createTempFile(prefix = "blocks", suffix = ".csv").apply {
            writeText(
                """
                Unit,Divisi,Komplek,Blok,Luas,Jumlah Pokok
                SMSE,SMSE3,SMSE14D49,P33,21.27,2651
                SMSE,SMSE3,SMSE14D49,Q31,14.97,1730
                SMSE,SMSE3,SMSE14D49,P33,21.27,2651
                SMSE,SMSE3,SMSE14D49,Q32,34.5,4435
                """.trimIndent(),
            )
        }.toFile()

        val blockOptions = parseBlockOptionsFromCsv(csvFile)

        assertEquals(listOf("P33", "Q31", "Q32"), blockOptions)
    }

    @Test
    fun `parseBlockOptionsFromCsv sorts block values naturally`() {
        val csvFile = createTempFile(prefix = "blocks-natural", suffix = ".csv").apply {
            writeText(
                """
                Unit,Divisi,Komplek,Blok,Luas,Jumlah Pokok
                SMSE,SMSE3,SMSE14D49,P10,21.27,2651
                SMSE,SMSE3,SMSE14D49,P2,14.97,1730
                SMSE,SMSE3,SMSE14D49,Q11,34.5,4435
                SMSE,SMSE3,SMSE14D49,Q2,10.5,1435
                SMSE,SMSE3,SMSE14D49,P3,10.5,1435
                """.trimIndent(),
            )
        }.toFile()

        val blockOptions = parseBlockOptionsFromCsv(csvFile)

        assertEquals(listOf("P2", "P3", "P10", "Q2", "Q11"), blockOptions)
    }

    @Test
    fun `parseBlockOptionsFromCsv returns empty list when block column is missing`() {
        val csvFile = createTempFile(prefix = "blocks-missing", suffix = ".csv").apply {
            writeText(
                """
                Unit,Divisi,Komplek,Luas
                SMSE,SMSE3,SMSE14D49,21.27
                """.trimIndent(),
            )
        }.toFile()

        val blockOptions = parseBlockOptionsFromCsv(csvFile)

        assertTrue(blockOptions.isEmpty())
    }

    @Test
    fun `parseBlockOptionsFromCsv accepts block column aliases`() {
        val csvFile = createTempFile(prefix = "blocks-alias", suffix = ".csv").apply {
            writeText(
                """
                Unit,Divisi,Kode Blok,Luas
                SMSE,SMSE3,P33,21.27
                SMSE,SMSE3,Q31,14.97
                """.trimIndent(),
            )
        }.toFile()

        val blockOptions = parseBlockOptionsFromCsv(csvFile)

        assertEquals(listOf("P33", "Q31"), blockOptions)
    }
}
