package io.github.eyalshimshi.qrscanner.content

import org.junit.Assert.assertEquals
import org.junit.Test

class CsvTest {

    @Test
    fun quotesOnlyWhenNeeded() {
        assertEquals("plain", Csv.field("plain"))
        assertEquals("\"a,b\"", Csv.field("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.field("say \"hi\""))
        assertEquals("\"two\nlines\"", Csv.field("two\nlines"))
        assertEquals("a,\"b,c\",d", Csv.row(listOf("a", "b,c", "d")))
    }

    @Test
    fun formulasBecomeText() {
        assertEquals("'=HYPERLINK(1)", Csv.field("=HYPERLINK(1)"))
        assertEquals("'+972501234567", Csv.field("+972501234567"))
        assertEquals("'-1", Csv.field("-1"))
        assertEquals("'@SUM(A1)", Csv.field("@SUM(A1)"))
        assertEquals("\"'=1,2\"", Csv.field("=1,2"))
    }
}
