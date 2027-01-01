package dk.arnested.shelters.car

import androidx.car.app.model.Distance
import kotlin.test.Test
import kotlin.test.assertEquals

class FormattingTest {
    @Test
    fun `distances have fewer digits when they are long`() {
        fun check(
            meters: Double,
            expected: Double,
            unit: Int,
        ) = distanceOf(meters).let {
            assertEquals(expected, it.displayDistance)
            assertEquals(unit, it.displayUnit)
        }

        check(0.0, 0.0, Distance.UNIT_METERS)
        check(449.0, 450.0, Distance.UNIT_METERS)
        check(960.0, 1.0, Distance.UNIT_KILOMETERS_P1)
        check(1_240.0, 1.2, Distance.UNIT_KILOMETERS_P1)
        check(9_960.0, 10.0, Distance.UNIT_KILOMETERS)
        check(12_600.0, 13.0, Distance.UNIT_KILOMETERS)
    }
}
