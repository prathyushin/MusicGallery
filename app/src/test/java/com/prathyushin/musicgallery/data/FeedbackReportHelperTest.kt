package com.prathyushin.musicgallery.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FeedbackReportHelperTest {

    @Test
    fun reportCategoriesUseStableApiValues() {
        assertEquals("BUG_CRASH", FeedbackCategory.BUG_CRASH.wireValue)
        assertEquals("FEATURE_IDEA", FeedbackCategory.FEATURE_IDEA.wireValue)
        assertEquals("UI_UX", FeedbackCategory.UI_UX.wireValue)
        assertEquals("GENERAL", FeedbackCategory.GENERAL.wireValue)
    }

    @Test
    fun reportCategoriesHaveDistinctValuesAndReadableLabels() {
        val values = FeedbackCategory.entries.map { it.wireValue }
        assertEquals(4, values.distinct().size)
        assertNotEquals(FeedbackCategory.BUG_CRASH.wireValue, FeedbackCategory.GENERAL.wireValue)
        FeedbackCategory.entries.forEach { category ->
            assertEquals(false, category.label.isBlank())
        }
    }
}
