package dk.arnested.shelters.car

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.text.Spanned
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.info.EnergyLevel
import androidx.car.app.model.DistanceSpan
import androidx.car.app.testing.TestCarContext
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "da")
class RangeTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    private fun Context.textFor(
        range: Double,
        distance: Double?,
    ): String {
        val text = rangeText(range, distance) as Spanned
        val span = text.getSpans(0, text.length, DistanceSpan::class.java).single()
        assertEquals(distanceOf(range), span.distance)
        return text.replaceRange(text.getSpanStart(span), text.getSpanEnd(span), "#").toString()
    }

    @Test
    fun `tells if the car can reach the place`() {
        assertEquals("Rækkevidde: #", context.textFor(130_000.0, null))
        assertEquals("Rækkevidde: #", context.textFor(130_000.0, 0.0))
        assertEquals("Rækkevidde: #", context.textFor(130_000.0, 103_900.0))
        assertEquals("Tæt på bilens rækkevidde: #", context.textFor(130_000.0, 104_100.0))
        assertEquals("Tæt på bilens rækkevidde: #", context.textFor(130_000.0, 129_900.0))
        assertEquals("Uden for bilens rækkevidde: #", context.textFor(130_000.0, 130_100.0))
    }

    @Test
    @Config(qualifiers = "en")
    fun `tells it in English`() {
        assertEquals("Range: #", context.textFor(130_000.0, 50_000.0))
        assertEquals("Close to the range of the car: #", context.textFor(130_000.0, 120_000.0))
        assertEquals("Beyond the range of the car: #", context.textFor(130_000.0, 140_000.0))
    }

    private fun level(
        meters: Float?,
        status: Int = CarValue.STATUS_SUCCESS,
    ) = EnergyLevel.Builder().setRangeRemainingMeters(CarValue(meters, 0, status)).build()

    @Test
    fun `uses the range only when the car knows it`() {
        assertEquals(210_000.0, rangeOf(level(210_000f)))
        assertNull(rangeOf(level(0f)))
        assertNull(rangeOf(level(-1f)))
        assertNull(rangeOf(level(Float.NaN)))
        assertNull(rangeOf(level(null, CarValue.STATUS_UNAVAILABLE)))
        assertNull(rangeOf(level(210_000f, CarValue.STATUS_UNIMPLEMENTED)))
        assertNull(rangeOf(EnergyLevel.Builder().build()))
    }

    @Test
    fun `asks for the permission of the platform`() {
        assertEquals("com.google.android.gms.permission.CAR_FUEL", CarRangeSource(TestCarContext.createCarContext(context)).permission)

        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_AUTOMOTIVE, true)
        assertEquals("android.car.permission.CAR_ENERGY", CarRangeSource(TestCarContext.createCarContext(context)).permission)
    }
}
