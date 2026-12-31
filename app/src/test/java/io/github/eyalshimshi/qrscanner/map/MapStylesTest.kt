package io.github.eyalshimshi.qrscanner.map

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapStylesTest {

    private val style = """
        {"version":8,"glyphs":"https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf","layers":[
          {"id":"background","type":"background","paint":{"background-color":"rgb(12,12,12)"}},
          {"id":"water","type":"fill","paint":{"fill-color":"rgb(27 ,27 ,29)"}},
          {"id":"place","type":"symbol","layout":{"text-field":["case",["has","name:nonlatin"],["concat",["get","name:latin"],"\n",["get","name:nonlatin"]],["coalesce",["get","name_en"],["get","name"]]]},
            "paint":{"text-color":"hsla(0,0%,85%,0.53)","text-halo-color":"#000"}},
          {"id":"shield","type":"symbol","layout":{"text-field":["to-string",["get","ref"]]}}
        ]}
    """.trimIndent()

    private fun layers(json: String) = Json.parseToJsonElement(json).jsonObject["layers"]!!.jsonArray.map { it.jsonObject }

    @Test
    fun labelsShowOneNameInTheAppsLanguage() {
        val hebrew = layers(MapStyles.prepare(style, hebrew = true, surface = null))
        assertEquals("""["coalesce",["get","name:he"],["get","name"]]""", hebrew[2]["layout"]!!.jsonObject["text-field"].toString())
        val english = layers(MapStyles.prepare(style, hebrew = false, surface = null))
        assertEquals("""["coalesce",["get","name:en"],["get","name_en"],["get","name:latin"],["get","name"]]""", english[2]["layout"]!!.jsonObject["text-field"].toString())
        // Road numbers aren't names, and without a surface the colors stay.
        assertEquals("""["to-string",["get","ref"]]""", english[3]["layout"]!!.jsonObject["text-field"].toString())
        assertEquals("rgb(12,12,12)", english[0]["paint"]!!.jsonObject["background-color"]!!.jsonPrimitive.content)
    }

    @Test
    fun theDarkMapTakesTheAppsSurfaceColor() {
        // Material's dark surface container, #211F26.
        val dark = layers(MapStyles.prepare(style, hebrew = true, surface = 0xFF211F26.toInt()))
        // Black becomes the surface itself; everything else gets lighter and brighter, keeping its order
        // and alpha, up to white.
        assertEquals("rgba(33,31,38,1)", dark[2]["paint"]!!.jsonObject["text-halo-color"]!!.jsonPrimitive.content)
        assertEquals("rgba(49,47,54,1)", dark[0]["paint"]!!.jsonObject["background-color"]!!.jsonPrimitive.content)
        assertEquals("rgba(68,66,76,1)", dark[1]["paint"]!!.jsonObject["fill-color"]!!.jsonPrimitive.content)
        assertEquals("rgba(255,255,255,0.53)", dark[2]["paint"]!!.jsonObject["text-color"]!!.jsonPrimitive.content)
        // URLs and names aren't colors.
        assertEquals("https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf", Json.parseToJsonElement(MapStyles.prepare(style, true, 0xFF211F26.toInt())).jsonObject["glyphs"]!!.jsonPrimitive.content)
    }

    @Test
    fun loadingAgainNamesTheSourcesAnew() {
        val withSources = """{"version":8,"sources":{"openmaptiles":{"type":"vector","url":"https://tiles.openfreemap.org/planet"}},
            "layers":[{"id":"background","type":"background","paint":{"background-color":"#f8f4f0"}},{"id":"water","type":"fill","source":"openmaptiles"}]}"""
        assertEquals(withSources, MapStyles.renamed(withSources, 0))
        val again = Json.parseToJsonElement(MapStyles.renamed(withSources, 2)).jsonObject
        assertEquals(setOf("openmaptiles~2"), again["sources"]!!.jsonObject.keys)
        val layers = again["layers"]!!.jsonArray.map { it.jsonObject }
        assertEquals("openmaptiles~2", layers[1]["source"]!!.jsonPrimitive.content)
        assertNull(layers[0]["source"])
        assertEquals(0xFFF8F4F0.toInt(), MapStyles.background(withSources))
    }

    @Test
    fun readsTheStylesColors() {
        assertArrayEquals(floatArrayOf(1f, 1f, 1f, 1f), MapStyles.parseColor("#fff"), 1e-6f)
        assertArrayEquals(floatArrayOf(0f, 0.2f, 0.4f, 0.6f), MapStyles.parseColor("#00336699"), 1e-6f)
        assertArrayEquals(floatArrayOf(80 / 255f, 78 / 255f, 78 / 255f, 1f), MapStyles.parseColor("rgba(80, 78, 78, 1)"), 1e-6f)
        assertArrayEquals(floatArrayOf(0.21f, 0.21f, 0.21f, 1f), MapStyles.parseColor("hsl(0,0%,21%)"), 1e-6f)
        assertArrayEquals(floatArrayOf(0f, 0.5f, 0f, 1f), MapStyles.parseColor("hsl(120, 100%, 25%)"), 1e-6f)
        assertNull(MapStyles.parseColor("water"))
        assertNull(MapStyles.parseColor("rgb(1,2)"))
        assertNull(MapStyles.parseColor("#12"))
    }
}
