package dk.arnested.shelters

import androidx.core.graphics.ColorUtils
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

/**
 * Makes a dark map from the style of the light map. Forests stay green and lakes stay blue.
 * The dark styles of OpenFreeMap show forests, lakes and roads in almost the same color.
 */
internal fun withDarkColors(style: String): String {
    val json = JSONObject(style)
    val layers = json.getJSONArray("layers")
    val dark = JSONArray()
    for (i in 0 until layers.length()) {
        val layer = layers.getJSONObject(i)
        // A light picture of mountains and valleys, for a map of the whole world.
        if (layer.optString("type") == "raster") continue
        layer.optJSONObject("paint")?.let { darken(it, layer) }
        dark.put(layer)
    }
    return json.put("layers", dark).toString()
}

private fun darken(
    paint: JSONObject,
    layer: JSONObject,
) {
    val isRoad = layer.optString("type") == "line" && layer.optString("source-layer") == "transportation"
    for (property in paint.keys().asSequence().toList()) {
        if (!property.endsWith("-color")) continue
        val lightness: (Float) -> Float =
            when {
                isRoad && "casing" in layer.optString("id") -> { _ -> ROAD_EDGE }
                isRoad -> { light -> ROAD * light }
                property == "text-color" -> { light -> TEXT - TEXT_RANGE * light }
                else -> { light -> TEXT - (TEXT - GROUND) * light }
            }
        paint.put(property, darken(paint.get(property), lightness))
    }
    // A pattern is a light picture, so its colors stay the same.
    if (paint.has("fill-pattern")) paint.put("fill-opacity", PATTERN_OPACITY)
}

/** A value is a color, or a list with colors in it, for example one color for each zoom level. */
private fun darken(
    value: Any,
    lightness: (Float) -> Float,
): Any =
    when (value) {
        is String -> parseColor(value)?.withLightness(lightness)?.toString() ?: value
        is JSONArray -> JSONArray((0 until value.length()).map { darken(value.get(it), lightness) })
        else -> value
    }

private class MapColor(
    val hue: Float,
    val saturation: Float,
    val lightness: Float,
    val alpha: Float,
) {
    /** Keeps the strength of the color. Saturation alone makes an almost white color brown when it becomes dark. */
    fun withLightness(change: (Float) -> Float): MapColor {
        val new = change(lightness)
        val strength = saturation * (1 - abs(2 * lightness - 1))
        return MapColor(hue, (strength / (1 - abs(2 * new - 1))).coerceAtMost(STRONGEST), new, alpha)
    }

    override fun toString() = String.format(Locale.ROOT, "hsla(%.0f,%.0f%%,%.0f%%,%.2f)", hue, saturation * 100, lightness * 100, alpha)
}

private val shortHex = Regex("#([0-9a-f])([0-9a-f])([0-9a-f])")
private val longHex = Regex("#([0-9a-f]{2})([0-9a-f]{2})([0-9a-f]{2})")
private val function = Regex("""(rgb|hsl)a?\(([^)]*)\)""")
private val separator = Regex("""[\s,/%]+""")

/** Returns null if the text is not a color. */
private fun parseColor(text: String): MapColor? {
    val color = text.trim().lowercase()
    shortHex.matchEntire(color)?.let { match -> return rgb(match.groupValues.drop(1).map { "$it$it".toInt(16) }) }
    longHex.matchEntire(color)?.let { match -> return rgb(match.groupValues.drop(1).map { it.toInt(16) }) }
    val (name, arguments) = function.matchEntire(color)?.destructured ?: return null
    val numbers = arguments.split(separator).filter { it.isNotEmpty() }.map { it.toFloatOrNull() ?: return null }
    if (numbers.size !in 3..4) return null
    val alpha = numbers.getOrElse(3) { 1f }
    return if (name == "hsl") {
        MapColor(numbers[0], numbers[1] / 100, numbers[2] / 100, alpha)
    } else {
        rgb(numbers.take(3).map { it.toInt() }, alpha)
    }
}

private fun rgb(
    values: List<Int>,
    alpha: Float = 1f,
): MapColor {
    val hsl = FloatArray(3)
    ColorUtils.RGBToHSL(values[0], values[1], values[2], hsl)
    return MapColor(hsl[0], hsl[1], hsl[2], alpha)
}

// The lightness goes from 0, which is black, to 1, which is white.
private const val GROUND = 0.16f
private const val TEXT = 0.92f
private const val TEXT_RANGE = 0.35f
private const val ROAD = 0.44f
private const val ROAD_EDGE = 0.1f

private const val STRONGEST = 0.5f
private const val PATTERN_OPACITY = 0.15
