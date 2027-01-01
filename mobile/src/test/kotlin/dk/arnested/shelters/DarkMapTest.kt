package dk.arnested.shelters

import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DarkMapTest {
    @Test
    fun `light ground becomes dark and keeps its hue`() {
        assertEquals("hsla(30,8%,19%,1.00)", darkColor("fill", "fill-color", "\"#f8f4f0\""))
        assertEquals("hsla(98", darkColor("fill", "fill-color", "\"hsla(98,61%,72%,0.7)\"").substringBefore(','))
    }

    @Test
    fun `understands all ways to write a color`() {
        val white = darkColor("fill", "fill-color", "\"#fff\"")
        for (color in listOf("#FFFFFF", "rgb(255, 255, 255)", "rgba(255,255,255,1)", "hsl(0,0%,100%)", "hsla(0 0% 100% / 1)")) {
            assertEquals(white, darkColor("fill", "fill-color", "\"$color\""), color)
        }
    }

    @Test
    fun `text becomes light`() {
        assertEquals("hsla(0,0%,92%,1.00)", darkColor("symbol", "text-color", "\"#000\""))
        assertEquals("hsla(0,0%,16%,1.00)", darkColor("symbol", "text-halo-color", "\"#fff\""))
    }

    @Test
    fun `roads are lighter than the ground and their edges are darker`() {
        assertEquals("hsla(0,0%,44%,1.00)", darkColor("line", "line-color", "\"#fff\"", id = "road_minor"))
        assertEquals("hsla(0,0%,10%,1.00)", darkColor("line", "line-color", "\"#ccc\"", id = "road_minor_casing"))
    }

    @Test
    fun `changes only the colors in an expression`() {
        assertEquals(
            """["interpolate",["linear"],["zoom"],9,"hsla(0,0%,16%,1.00)",12,"hsla(0,0%,92%,1.00)"]""",
            darkColor("fill", "fill-color", """["interpolate",["linear"],["zoom"],9,"#fff",12,"#000"]"""),
        )
    }

    @Test
    fun `removes pictures and keeps the rest of the style`() {
        val style =
            JSONObject(
                withDarkColors("""{"version":8,"glyphs":"g","layers":[{"id":"a","type":"raster"},{"id":"b","type":"symbol"}]}"""),
            )

        assertEquals("g", style.getString("glyphs"))
        assertEquals(1, style.getJSONArray("layers").length())
        assertEquals("b", style.getJSONArray("layers").getJSONObject(0).getString("id"))
    }

    private fun darkColor(
        type: String,
        property: String,
        value: String,
        id: String = "layer",
    ): String {
        val source = if (type == "line") "transportation" else "other"
        val style = """{"layers":[{"id":"$id","type":"$type","source-layer":"$source","paint":{"$property":$value}}]}"""
        return JSONObject(withDarkColors(style))
            .getJSONArray("layers")
            .getJSONObject(0)
            .getJSONObject("paint")
            .get(property)
            .toString()
    }
}
