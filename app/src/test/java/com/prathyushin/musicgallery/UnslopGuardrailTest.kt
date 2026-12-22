package com.prathyushin.musicgallery

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated static anti-slop guardrails enforcing the Dr. Unslopovich remediation blueprint.
 * Runs on every JVM unit-test pass to prevent regressions in touch targets, sparkle icons,
 * heavy FontWeight.Black display text, AI-hype copy, and documented waivers.
 */
class UnslopGuardrailTest {

    private fun resolveProjectRoot(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        return when {
            File(cwd, "app/src/main/java").exists() -> cwd
            File(cwd.parentFile, "app/src/main/java").exists() -> cwd.parentFile
            else -> cwd
        }
    }

    private fun mainKotlinFiles(): List<File> {
        val srcRoot = File(resolveProjectRoot(), "app/src/main/java/com/prathyushin/musicgallery")
        return srcRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

    @Test
    fun zeroSparkleIconsAcrossCodebase() {
        val hits = mainKotlinFiles().filter { file ->
            val text = file.readText()
            text.contains("AutoAwesome") || text.contains("AutoAwesomeMosaic")
        }.map { it.name }
        assertTrue("Replace AutoAwesome sparkle icons with MusicGalleryIcons: $hits", hits.isEmpty())
    }

    @Test
    fun zeroFontWeightBlackOutsideTypographyTokens() {
        val allowed = setOf("TypographyTokens.kt", "MusicGalleryTypography.kt")
        val hits = mainKotlinFiles().filter { file ->
            file.name !in allowed && (
                file.readText().contains("FontWeight.Black") ||
                    file.readText().contains("FontWeight.W900")
                )
        }.map { it.name }
        assertTrue("Step down FontWeight.Black to Bold/SemiBold via LocalMusicGalleryType: $hits", hits.isEmpty())
    }

    @Test
    fun zeroAiHypeCopyInUi() {
        val banned = listOf("Next-gen offline audio engine", "AI-powered", "revolutionary")
        val hits = mainKotlinFiles().filter { file ->
            val text = file.readText()
            banned.any { phrase -> text.contains(phrase, ignoreCase = true) }
        }.map { it.name }
        assertTrue("Remove AI-hype copy from UI files: $hits", hits.isEmpty())
    }

    @Test
    fun zeroDisabledMinimumTouchTargetEnforcement() {
        val hits = mainKotlinFiles().filter { file ->
            val text = file.readText()
            text.contains("LocalMinimumInteractiveComponentSize") && text.contains("Dp.Unspecified")
        }.map { it.name }
        assertTrue("Never disable LocalMinimumInteractiveComponentSize with Dp.Unspecified: $hits", hits.isEmpty())
    }

    @Test
    fun sharedChromeMeets48dpTouchTargetsAnd200PercentFontScaleContract() {
        val root = resolveProjectRoot()
        val miniPlayer = File(root, "app/src/main/java/com/prathyushin/musicgallery/ui/components/LiquidMiniPlayer.kt").readText()
        val compactBtn = File(root, "app/src/main/java/com/prathyushin/musicgallery/ui/components/CompactTactileIconButton.kt").readText()
        val bottomNav = File(root, "app/src/main/java/com/prathyushin/musicgallery/ui/components/LiquidBottomNav.kt").readText()

        assertTrue(compactBtn.contains("sizeIn(minWidth = 48.dp, minHeight = 48.dp)"))
        assertTrue(miniPlayer.contains("CompactTactileIconButton"))
        assertTrue(miniPlayer.contains("heightIn(min ="))
        assertTrue(miniPlayer.contains("mergeDescendants = true"))
        assertTrue(bottomNav.contains("heightIn(min = 48.dp)"))
        assertTrue(bottomNav.contains("heightIn(min = 50.dp)"))
        assertTrue(bottomNav.contains("Role.Tab"))
    }

    @Test
    fun unslopStandingContextAndWaiversAreDocumented() {
        val chart = File(resolveProjectRoot(), ".unslop-anything/chart.md")
        assertTrue(".unslop-anything/chart.md must exist", chart.exists())
        val content = chart.readText()
        assertTrue(content.contains("TactileDeckRenderers.kt"))
        assertTrue(content.contains("AlertDialog"))
        assertTrue(content.contains("audioSpecLabel"))
    }

    @Test
    fun zeroPersonalGmailAddressesInAppSource() {
        val hits = mainKotlinFiles().filter { file ->
            file.readText().contains("@gmail.com", ignoreCase = true)
        }.map { it.name }
        assertTrue("Never hardcode personal Gmail addresses in app source: $hits", hits.isEmpty())
    }

    @Test
    fun settingsSectionHeadersAreCenteredAndFreeOfAllCapsEyebrows() {
        val settings = File(
            resolveProjectRoot(),
            "app/src/main/java/com/prathyushin/musicgallery/ui/screens/SettingsAndAboutScreen.kt"
        ).readText()
        assertTrue(settings.contains("horizontalArrangement = Arrangement.Center"))
        assertTrue(settings.contains("textAlign = TextAlign.Center"))
        assertTrue(settings.contains("tactilePress(pressedScale = 0.98f"))
        val bannedCaps = listOf(
            "DESIGN & PLAYER",
            "LIBRARY & ATMOSPHERE",
            "OPTIONAL NETWORK & SERVERS",
            "BACKUP, SYSTEM & ABOUT",
            "Report a bug or send feedback →"
        )
        val remaining = bannedCaps.filter { settings.contains(it) }
        assertTrue("Settings should not contain ALL-CAPS eyebrows or slop arrows: $remaining", remaining.isEmpty())
        val heroIdx = settings.indexOf("SettingsProfileHeroHeader(")
        val firstCardIdx = settings.indexOf("TelegramSettingsGroupCard")
        assertTrue("Telegram-style Profile hero must appear above grouped settings cards", heroIdx in 1 until firstCardIdx)
        assertTrue("Profile hero must load real avatar via ProfileAvatarStore", settings.contains("ProfileAvatarStore.loadAvatarBitmap"))
        val profile = File(
            resolveProjectRoot(),
            "app/src/main/java/com/prathyushin/musicgallery/ui/screens/ProfileScreen.kt"
        ).readText()
        assertTrue("ProfileScreen must not use Dynamic Island LiquidMetaballProfileHeader", !profile.contains("LiquidMetaballProfileHeader("))
    }
}
