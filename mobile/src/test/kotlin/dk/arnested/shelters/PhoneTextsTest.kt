package dk.arnested.shelters

import android.content.Context
import androidx.compose.ui.text.LinkAnnotation
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import dk.arnested.shelters.car.R as CarR

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "da")
class PhoneTextsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `distances have fewer digits when they are long`() {
        assertEquals("0 m", context.distanceText(0.0))
        assertEquals("450 m", context.distanceText(449.0))
        assertEquals("1,0 km", context.distanceText(960.0))
        assertEquals("1,2 km", context.distanceText(1_240.0))
        assertEquals("10 km", context.distanceText(9_960.0))
        assertEquals("13 km", context.distanceText(12_600.0))
    }

    @Test
    @Config(qualifiers = "en")
    fun `distances in English have a decimal point`() {
        assertEquals("1.2 km", context.distanceText(1_240.0))
    }

    @Test
    fun `repairs links and ignores texts that are not links`() {
        assertEquals("http://example.com/a?b=1", webAddressOf(" http://example.com/a?b=1   "))
        assertEquals("https://www.nst.dk/flyvestationen", webAddressOf("www.nst.dk/flyvestationen"))
        assertEquals("https://naturskolen.viborg.dk", webAddressOf("naturskolen.viborg.dk      "))
        assertEquals("https://Www.gredstedbrofdf.dk", webAddressOf("//Www.gredstedbrofdf.dk"))
        assertNull(webAddressOf("Gratis"))
        assertNull(webAddressOf("javascript:alert(1)"))
        assertNull(webAddressOf("  "))
        assertNull(webAddressOf(null))
    }

    @Test
    fun `shows a link that is not a web address as text`() {
        assertEquals("info@example.com", linkTextOf(" info@example.com  "))
        assertEquals("Gratis", linkTextOf("Gratis"))
        assertNull(linkTextOf("www.example.com"))
        assertNull(linkTextOf("http://"))
        assertNull(linkTextOf("  "))
        assertNull(linkTextOf(null))
    }

    @Test
    fun `finds phone numbers but not numbers for payment`() {
        assertEquals("12345678", phoneNumberOf("Ring til 12345678. "))
        assertEquals("12345678", phoneNumberOf("Anne Hansen telefon 12 34 56 78"))
        assertEquals("12345678", phoneNumberOf("Betaling via mobilepay til Anne tlf. 12345678"))
        assertEquals("+4512345678", phoneNumberOf("+45 12 34 56 78"))
        assertEquals("12345678", phoneNumberOf("12345678"))
        assertNull(phoneNumberOf("Mobilepay 12345678, 40 kr for overnatning"))
        assertNull(phoneNumberOf("MobilePay: #123456"))
        assertNull(phoneNumberOf("12345678 (MobilePay)"))
        assertNull(phoneNumberOf("Betal på mobil 12345678"))
        assertNull(phoneNumberOf("Mobil 12345678 (MobilePay)"))
        assertNull(phoneNumberOf("20270101 - 20270301 lukket"))
        assertEquals("12345678", phoneNumberOf("Mobil: 12345678"))
        assertEquals("23456789", phoneNumberOf("Betal på mobil 12345678, ring til 23456789"))
        assertNull(phoneNumberOf("Telefon 123456789"))
        assertNull(phoneNumberOf("https://example.com/12345678"))
        assertNull(phoneNumberOf("info@example.com"))
    }

    @Test
    fun `finds email addresses`() {
        assertEquals("info@example.com", emailAddressOf(" info@example.com "))
        assertEquals("a.b-c@mail.example.com", emailAddressOf("Booking via mail : a.b-c@mail.example.com eller via hjemmeside"))
        assertEquals("info@example.com", emailAddressOf("Skriv til info@example.com."))
        assertNull(emailAddressOf("Der skal bookes på mail senest en uge før"))
        assertNull(emailAddressOf("https://example.com/@place.html"))
        assertNull(emailAddressOf(null))
    }

    @Test
    fun `the texts in Android Auto are about the phone`() {
        for (text in listOf(
            CarR.string.nearby_turned_off,
            CarR.string.permission_message,
            CarR.string.permission_denied,
            CarR.string.navigate_error,
            CarR.string.range_message,
            CarR.string.range_denied,
        )) {
            assertTrue("telefon" in context.getString(text).lowercase(), context.getString(text))
        }
    }

    @Test
    fun `the permission messages fit in two lines in Android Auto`() {
        assertTrue(context.getString(CarR.string.permission_message).length <= 90)
        assertTrue(context.getString(CarR.string.range_message).length <= 90)
    }

    @Test
    @Config(qualifiers = "en")
    fun `the permission messages in English fit in two lines in Android Auto`() {
        assertTrue(context.getString(CarR.string.permission_message).length <= 90)
        assertTrue(context.getString(CarR.string.range_message).length <= 90)
    }

    @Test
    fun `finds the web addresses in a text without the punctuation`() {
        val text = withLinks("Se https://example.com/a, og (http://example.com/b).", null)

        assertEquals("Se https://example.com/a, og (http://example.com/b).", text.text)
        assertEquals(
            listOf("https://example.com/a", "http://example.com/b"),
            text.getLinkAnnotations(0, text.length).map { (it.item as LinkAnnotation.Url).url },
        )
    }
}
