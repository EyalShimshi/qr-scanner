package io.github.eyalshimshi.qrscanner.map

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Fits OpenFreeMap's bundled styles to the app (SPEC.md D-42). Labels show one name, in the app's
 * language, instead of both the Latin and the local one. On the dark map every color is lifted onto
 * the app's surface color and brightened, so the map is a little lighter than the style's near-black,
 * its streets and labels easier to read, and it takes the app's tint, wallpaper colors included. Pure,
 * so it's unit-tested.
 */
object MapStyles {

    /** The bundled styles, in `assets/`: OpenFreeMap's Liberty and Dark. */
    const val LIGHT_ASSET = "map/liberty.json"
    const val DARK_ASSET = "map/dark.json"

    /**
     * [style] with its labels in Hebrew ([hebrew]) or English, and on the dark map, every color lifted
     * toward [surface] (ARGB; null leaves the colors alone).
     */
    fun prepare(style: String, hebrew: Boolean, surface: Int?): String =
        Json.encodeToString(JsonElement.serializer(), rewrite(Json.parseToJsonElement(style), hebrew, surface))

    /**
     * [style] with its sources named anew for [generation] (0 leaves it as it is). Set again, MapLibre
     * drops the old sources' tiles, failed ones too, and asks for each one again; the ones that came are
     * still in its cache. The same names would keep the failed tiles empty ([MapLoad]).
     */
    fun renamed(style: String, generation: Int): String {
        if (generation == 0) return style
        val root = Json.parseToJsonElement(style).jsonObject
        val sources = root["sources"] as? JsonObject ?: return style
        fun name(id: String) = "$id~$generation"
        val layers = (root["layers"] as? JsonArray).orEmpty().map { layer ->
            val source = ((layer as? JsonObject)?.get("source") as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (layer is JsonObject && source != null && source in sources) JsonObject(layer + ("source" to JsonPrimitive(name(source)))) else layer
        }
        val renamed = root + mapOf("sources" to JsonObject(sources.mapKeys { name(it.key) }), "layers" to JsonArray(layers))
        return Json.encodeToString(JsonElement.serializer(), JsonObject(renamed))
    }

    /** The color (ARGB) of [style]'s background layer, which shows before its tiles; null if it isn't one plain color. */
    fun background(style: String): Int? {
        val layers = Json.parseToJsonElement(style).jsonObject["layers"] as? JsonArray ?: return null
        val layer = layers.filterIsInstance<JsonObject>().firstOrNull { (it["type"] as? JsonPrimitive)?.content == "background" } ?: return null
        val color = ((layer["paint"] as? JsonObject)?.get("background-color") as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        val rgba = parseColor(color) ?: return null
        val channels = rgba.map { (it.coerceIn(0f, 1f) * 255f).roundToInt() }
        return (channels[3] shl 24) or (channels[0] shl 16) or (channels[1] shl 8) or channels[2]
    }

    private fun rewrite(element: JsonElement, hebrew: Boolean, surface: Int?): JsonElement = when (element) {
        is JsonObject -> JsonObject(
            element.mapValues { (key, value) ->
                if (key == "text-field" && value.toString().contains("name")) labels(hebrew) else rewrite(value, hebrew, surface)
            },
        )
        is JsonArray -> JsonArray(element.map { rewrite(it, hebrew, surface) })
        is JsonPrimitive -> {
            val color = if (surface != null && element.isString) parseColor(element.content) else null
            if (color != null && surface != null) JsonPrimitive(format(lift(color, surface))) else element
        }
    }

    /** A place's name in the app's language, else its own (OpenMapTiles' name fields). */
    private fun labels(hebrew: Boolean): JsonArray {
        val fields = if (hebrew) listOf("name:he", "name") else listOf("name:en", "name_en", "name:latin", "name")
        return JsonArray(listOf(JsonPrimitive("coalesce")) + fields.map { JsonArray(listOf(JsonPrimitive("get"), JsonPrimitive(it))) })
    }

    /**
     * The [surface] plus the color brightened by [GAIN]: black becomes the surface, and the style's dim
     * roads and labels get the contrast back (alpha stays; [format] caps at white).
     */
    internal fun lift(rgba: FloatArray, surface: Int): FloatArray = floatArrayOf(
        ((surface shr 16) and 0xff) / 255f + rgba[0] * GAIN,
        ((surface shr 8) and 0xff) / 255f + rgba[1] * GAIN,
        (surface and 0xff) / 255f + rgba[2] * GAIN,
        rgba[3],
    )

    private const val GAIN = 1.3f

    internal fun format(rgba: FloatArray): String {
        val channels = (0..2).joinToString(",") { (rgba[it].coerceIn(0f, 1f) * 255f).roundToInt().toString() }
        val alpha = String.format(Locale.US, "%.3f", rgba[3].coerceIn(0f, 1f)).trimEnd('0').trimEnd('.')
        return "rgba($channels,${alpha.ifEmpty { "0" }})"
    }

    /** A CSS color as the styles write it (#rgb, #rrggbb, #rrggbbaa, rgb(), rgba(), hsl(), hsla()), as r, g, b, a from 0 to 1. */
    internal fun parseColor(text: String): FloatArray? {
        val value = text.trim().lowercase(Locale.US)
        if (value.startsWith("#")) return parseHex(value.substring(1))
        val match = FUNCTION.matchEntire(value) ?: return null
        val name = match.groupValues[1]
        val parts = match.groupValues[2].split(',').map { it.trim() }
        if (parts.size != (if (name.endsWith("a")) 4 else 3)) return null
        val alpha = if (parts.size == 4) number(parts[3]) ?: return null else 1f
        return if (name.startsWith("rgb")) {
            val channels = parts.take(3).map { part ->
                if (part.endsWith("%")) number(part.dropLast(1))?.div(100f) else number(part)?.div(255f)
            }
            if (channels.any { it == null }) return null
            floatArrayOf(channels[0]!!, channels[1]!!, channels[2]!!, alpha)
        } else {
            val hue = number(parts[0]) ?: return null
            val saturation = number(parts[1].removeSuffix("%"))?.div(100f) ?: return null
            val lightness = number(parts[2].removeSuffix("%"))?.div(100f) ?: return null
            hsl(hue, saturation, lightness, alpha)
        }
    }

    private fun parseHex(digits: String): FloatArray? {
        if (digits.any { Character.digit(it, 16) < 0 }) return null
        val full = when (digits.length) {
            3, 4 -> digits.flatMap { listOf(it, it) }.joinToString("")
            6, 8 -> digits
            else -> return null
        }
        val values = full.chunked(2).map { it.toInt(16) / 255f }
        return floatArrayOf(values[0], values[1], values[2], values.getOrElse(3) { 1f })
    }

    private fun hsl(hue: Float, saturation: Float, lightness: Float, alpha: Float): FloatArray {
        val c = (1f - abs(2f * lightness - 1f)) * saturation
        val h = ((hue % 360f) + 360f) % 360f / 60f
        val x = c * (1f - abs(h % 2f - 1f))
        val (r, g, b) = when (h.toInt()) {
            0 -> Triple(c, x, 0f)
            1 -> Triple(x, c, 0f)
            2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c)
            4 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = lightness - c / 2f
        return floatArrayOf(r + m, g + m, b + m, alpha)
    }

    private fun number(text: String): Float? = text.trim().toFloatOrNull()

    private val FUNCTION = Regex("""(rgba?|hsla?)\(([^)]*)\)""")
}
