package dk.arnested.shelters.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class LicensesTest {
    @Test
    fun `removes only the line breaks that are there because a line is full`() {
        val text =
            """
            # First library

            Copyright One
            Copyright Two

            Permission is hereby granted, free of charge, to any person
            obtaining a copy of this software, if the person agrees to this:
            * Redistributions of source code must retain the above copyright
              notice.

            # Second library

            Text
            """.trimIndent()

        assertEquals(
            listOf(
                License(
                    "First library",
                    listOf(
                        "Copyright One\nCopyright Two",
                        "Permission is hereby granted, free of charge, to any person obtaining a copy of this software, " +
                            "if the person agrees to this:\n" +
                            "* Redistributions of source code must retain the above copyright notice.",
                    ),
                ),
                License("Second library", listOf("Text")),
            ),
            licensesIn(text),
        )
    }

    @Test
    fun `contains the full text of the Apache License`() {
        val apache = ApplicationProvider.getApplicationContext<Application>().licenses().first()

        assertEquals("Apache License 2.0", apache.title)
        assertTrue(apache.paragraphs.any { "TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION" in it })
        assertTrue(apache.paragraphs.any { it.startsWith("9. Accepting Warranty or Additional Liability.") })
    }
}
