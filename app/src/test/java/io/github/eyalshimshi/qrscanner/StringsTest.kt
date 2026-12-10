package io.github.eyalshimshi.qrscanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Every English string has a Hebrew translation with the same placeholders. */
class StringsTest {

    private val placeholder = Regex("""%(\d+\$)?[sdf]""")

    /** Translatable strings and plural forms ("name#quantity") with their text. */
    private fun load(path: String): Map<String, String> {
        val file = File(path)
        assertTrue("Missing ${file.absolutePath}", file.exists())
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val result = LinkedHashMap<String, String>()
        val strings = document.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val element = strings.item(i) as Element
            if (element.getAttribute("translatable") != "false") result[element.getAttribute("name")] = element.textContent
        }
        val plurals = document.getElementsByTagName("plurals")
        for (i in 0 until plurals.length) {
            val element = plurals.item(i) as Element
            val items = element.getElementsByTagName("item")
            for (j in 0 until items.length) {
                val item = items.item(j) as Element
                result[element.getAttribute("name") + "#" + item.getAttribute("quantity")] = item.textContent
            }
        }
        return result
    }

    private fun placeholders(text: String) = placeholder.findAll(text).map { it.value }.sorted().toList()

    @Test
    fun hebrewMatchesEnglish() {
        val english = load("src/main/res/values/strings.xml")
        val hebrew = load("src/main/res/values-iw/strings.xml")
        val strings = english.keys.filter { '#' !in it }
        assertEquals("Hebrew strings", strings.toSet(), hebrew.keys.filter { '#' !in it }.toSet())
        for (name in strings) {
            assertEquals("Placeholders in $name", placeholders(english.getValue(name)), placeholders(hebrew.getValue(name)))
        }
        // Plurals: Hebrew has its own quantities, but must have "other" with the same placeholders.
        for (other in english.keys.filter { it.endsWith("#other") }) {
            assertTrue("Hebrew $other", other in hebrew)
            assertEquals("Placeholders in $other", placeholders(english.getValue(other)), placeholders(hebrew.getValue(other)))
        }
    }
}
