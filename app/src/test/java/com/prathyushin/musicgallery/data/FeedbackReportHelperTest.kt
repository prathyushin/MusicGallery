package com.prathyushin.musicgallery.data

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeedbackReportHelperTest {

    @Test
    fun reportBodyIncludesDiagnosticsAndOptionalCrashTrace() {
        val body = FeedbackReportHelper.buildReportBody(
            category = FeedbackCategory.BUG_CRASH,
            userMessage = "Top bar clipped on small phone",
            includeDiagnostics = true,
            customization = AppCustomization(isLightMode = true, experienceMode = ExperienceMode.PURE_PLAYER),
            lastCrash = "2026-12-13 22:30:00" to "NullPointerException at MainActivity.kt:42"
        )
        assertTrue(body.contains("Top bar clipped on small phone"))
        assertTrue(body.contains("Pure Player"))
        assertTrue(body.contains("White Mode"))
        assertTrue(body.contains("NullPointerException at MainActivity.kt:42"))
    }

    @Test
    fun gitHubIssueUriEncodesTitleLabelAndBody() {
        val uri = FeedbackReportHelper.buildGitHubIssueUri(
            category = FeedbackCategory.FEATURE_IDEA,
            userMessage = "Add sleep timer fade out",
            includeDiagnostics = false,
            customization = AppCustomization()
        )
        val raw = uri.toString()
        assertTrue(raw.startsWith(FeedbackReportHelper.GITHUB_ISSUES_URL))
        assertTrue(raw.contains("labels=enhancement"))
        assertTrue(raw.contains("Add%20sleep%20timer%20fade%20out"))
    }
}
