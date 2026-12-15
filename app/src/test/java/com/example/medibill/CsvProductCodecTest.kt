package com.example.medibill

import com.example.medibill.domain.CsvProductCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CsvProductCodecTest {

    @Test
    fun parseProductsCsv_importsValidRowsAndReportsSkippedRows() {
        val csv = """
            name,strength,generic,manufacturer,unit,price
            Napa,500mg,Paracetamol,Beximco,Strip,12.00
            "Seclo, 20",20mg,Omeprazole,"Square Pharmaceuticals",Strip,70
            ,10mg,Cetirizine,Incepta,Strip,30
            Sergel,20mg,Esomeprazole,Healthcare,Strip,invalid
            Oral Saline,,ORS,SMC,Sachet,
        """.trimIndent()

        val result = CsvProductCodec.parseProductsCsv(csv)
        assertEquals(3, result.imported.size)
        assertEquals(2, result.skipped.size)

        assertEquals("Napa", result.imported[0].name)
        assertEquals(1200L, result.imported[0].defaultPricePaisa)

        assertEquals("Seclo, 20", result.imported[1].name)
        assertEquals("Square Pharmaceuticals", result.imported[1].manufacturer)
        assertEquals(7000L, result.imported[1].defaultPricePaisa)

        assertEquals("Oral Saline", result.imported[2].name)
        assertNull(result.imported[2].defaultPricePaisa)

        assertEquals(4, result.skipped[0].rowNumber)
        assertEquals(5, result.skipped[1].rowNumber)
    }
}
