package dk.arnested.shelters.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class LongTextsTest {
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
                Section(
                    "First library",
                    listOf(
                        "Copyright One\nCopyright Two",
                        "Permission is hereby granted, free of charge, to any person obtaining a copy of this software, " +
                            "if the person agrees to this:\n" +
                            "* Redistributions of source code must retain the above copyright notice.",
                    ),
                ),
                Section("Second library", listOf("Text")),
            ),
            sectionsIn(text),
        )
    }

    @Test
    fun `contains the full text of the Apache License`() {
        val apache = ApplicationProvider.getApplicationContext<Application>().licenses().first()

        assertEquals("Apache License 2.0", apache.title)
        assertTrue(apache.paragraphs.any { "TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION" in it })
        assertTrue(apache.paragraphs.any { it.startsWith("9. Accepting Warranty or Additional Liability.") })
    }

    @Test
    fun `has the same privacy policy as the page on the internet`() {
        assertEquals(File("../PRIVACY.md").readText(), policyIn("en"))
        assertEquals(File("../PRIVACY.da.md").readText(), policyIn("da"))
    }

    @Test
    @Config(qualifiers = "da")
    fun `shows the privacy policy in the language of the user`() {
        val sections = ApplicationProvider.getApplicationContext<Application>().privacyPolicy()

        assertEquals("Privatlivspolitik for appen Sheltere", sections.first().title)
        assertTrue(sections.any { it.title == "Din placering" })
        assertEquals(
            "På engelsk: https://github.com/arnested/shelters-android/blob/main/PRIVACY.md",
            sections.last().paragraphs.last(),
        )
    }

    @Test
    fun `the privacy policy has no line breaks inside a sentence`() {
        for (language in listOf("en", "da")) {
            RuntimeEnvironment.setQualifiers(language)
            val paragraphs = ApplicationProvider.getApplicationContext<Application>().privacyPolicy().flatMap { it.paragraphs }

            val lines = paragraphs.flatMap { it.lines().drop(1) }
            assertEquals(emptyList(), lines.filterNot { it.startsWith("https://") })
        }
    }

    private fun policyIn(language: String): String {
        RuntimeEnvironment.setQualifiers(language)
        val resources = ApplicationProvider.getApplicationContext<Application>().resources
        return resources.openRawResource(R.raw.privacy).bufferedReader().use { it.readText() }
    }
}
