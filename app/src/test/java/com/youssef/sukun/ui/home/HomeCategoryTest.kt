package com.youssef.sukun.ui.home

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * There is no «قريبا» anywhere in the app: not a category, and not a chip that selects one.
 * The chip is a composable, so the second half is checked against the source the build
 * compiles, which is the thing that would actually regress.
 */
class HomeCategoryTest {

    @Test
    fun theCategoriesHaveNoUpcoming() {
        val names = HomeCategory.entries.map { it.name }
        assertFalse("UPCOMING must not exist", names.contains("UPCOMING"))
        assertTrue(names.containsAll(listOf("ALL", "AIRING", "TOP")))
    }

    @Test
    fun noChipSelectsUpcoming() {
        val source = File("src/main/java/com/youssef/sukun/ui/home/HomeScreen.kt")
        assertTrue("HomeScreen.kt must be readable from the test", source.exists())
        val text = source.readText()
        assertFalse(
            "a chip still selects HomeCategory.UPCOMING",
            text.contains("HomeCategory.UPCOMING")
        )
        assertFalse(
            "the «قريبا» chip text is still used",
            text.contains("R.string.section_soon")
        )
    }
}
