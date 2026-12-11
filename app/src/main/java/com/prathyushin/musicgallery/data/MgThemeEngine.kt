package com.prathyushin.musicgallery.data

import android.util.Base64

data class MgThemePackage(
    val id: String,
    val name: String,
    val author: String,
    val accentHex: String,
    val secondaryHex: String,
    val glassBlurDp: Float = 24f,
    val refractionStrength: Float = 0.65f,
    val cornerRadiusDp: Int = 24,
    val vinylPlatterHex: String = "#141418",
    val vinylLabelHex: String = "#D7FF35",
    val shaderSpeed: Float = 1.0f
)

/**
 * Sandboxed, portable `.mgtheme` Glass & Vinyl Skin package serializer.
 * Users can craft custom shader/vinyl skins in Glass Studio and share them
 * as `.mgtheme` JSON files or compact `mgtheme://v1/...` QR codes.
 */
object MgThemeEngine {
    val BUILT_IN_THEMES = listOf(
        MgThemePackage(
            id = "liquid_obsidian",
            name = "Liquid Obsidian",
            author = "Music Gallery",
            accentHex = "#D7FF35",
            secondaryHex = "#B44CFF",
            glassBlurDp = 26f,
            refractionStrength = 0.72f,
            cornerRadiusDp = 26,
            vinylPlatterHex = "#101116",
            vinylLabelHex = "#D7FF35",
            shaderSpeed = 1.0f
        ),
        MgThemePackage(
            id = "monsoon_neon",
            name = "Monsoon Neon",
            author = "Music Gallery",
            accentHex = "#22D3EE",
            secondaryHex = "#3B82F6",
            glassBlurDp = 30f,
            refractionStrength = 0.85f,
            cornerRadiusDp = 28,
            vinylPlatterHex = "#0B1622",
            vinylLabelHex = "#22D3EE",
            shaderSpeed = 1.25f
        ),
        MgThemePackage(
            id = "warm_vinyl_gold",
            name = "Warm Vinyl Gold",
            author = "Music Gallery",
            accentHex = "#F6A623",
            secondaryHex = "#EF4444",
            glassBlurDp = 20f,
            refractionStrength = 0.55f,
            cornerRadiusDp = 20,
            vinylPlatterHex = "#1A1410",
            vinylLabelHex = "#F6A623",
            shaderSpeed = 0.75f
        ),
        MgThemePackage(
            id = "frosted_minimal",
            name = "Frosted Studio",
            author = "Music Gallery",
            accentHex = "#E2E8F0",
            secondaryHex = "#94A3B8",
            glassBlurDp = 34f,
            refractionStrength = 0.45f,
            cornerRadiusDp = 18,
            vinylPlatterHex = "#18181B",
            vinylLabelHex = "#F8FAFC",
            shaderSpeed = 0.6f
        )
    )

    fun serializeJson(theme: MgThemePackage): String {
        fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
        return buildString {
            append("{")
            append("\"schema\":\"mgtheme.v1\",")
            append("\"id\":\"${esc(theme.id)}\",")
            append("\"name\":\"${esc(theme.name)}\",")
            append("\"author\":\"${esc(theme.author)}\",")
            append("\"accentHex\":\"${esc(theme.accentHex)}\",")
            append("\"secondaryHex\":\"${esc(theme.secondaryHex)}\",")
            append("\"glassBlurDp\":${theme.glassBlurDp},")
            append("\"refractionStrength\":${theme.refractionStrength},")
            append("\"cornerRadiusDp\":${theme.cornerRadiusDp},")
            append("\"vinylPlatterHex\":\"${esc(theme.vinylPlatterHex)}\",")
            append("\"vinylLabelHex\":\"${esc(theme.vinylLabelHex)}\",")
            append("\"shaderSpeed\":${theme.shaderSpeed}")
            append("}")
        }
    }

    fun parseJson(raw: String): MgThemePackage? {
        if (!raw.contains("\"schema\"") || !raw.contains("mgtheme.v1")) return null
        fun str(key: String, def: String): String =
            Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(raw)?.groupValues?.getOrNull(1) ?: def
        fun flt(key: String, def: Float): Float =
            Regex("\"$key\"\\s*:\\s*([0-9.]+)").find(raw)?.groupValues?.getOrNull(1)?.toFloatOrNull() ?: def
        fun intVal(key: String, def: Int): Int =
            Regex("\"$key\"\\s*:\\s*([0-9]+)").find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: def

        return MgThemePackage(
            id = str("id", "custom_${System.currentTimeMillis()}"),
            name = str("name", "Custom Glass"),
            author = str("author", "Community"),
            accentHex = str("accentHex", "#D7FF35"),
            secondaryHex = str("secondaryHex", "#B44CFF"),
            glassBlurDp = flt("glassBlurDp", 24f).coerceIn(4f, 48f),
            refractionStrength = flt("refractionStrength", 0.65f).coerceIn(0f, 1f),
            cornerRadiusDp = intVal("cornerRadiusDp", 24).coerceIn(8, 36),
            vinylPlatterHex = str("vinylPlatterHex", "#141418"),
            vinylLabelHex = str("vinylLabelHex", "#D7FF35"),
            shaderSpeed = flt("shaderSpeed", 1.0f).coerceIn(0.2f, 2.5f)
        )
    }

    fun toShareCode(theme: MgThemePackage): String {
        val bytes = serializeJson(theme).toByteArray(Charsets.UTF_8)
        val b64 = runCatching {
            Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }.getOrElse {
            java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        }
        return "mgtheme://v1/$b64"
    }

    fun fromShareCode(code: String): MgThemePackage? {
        val trimmed = code.trim()
        if (!trimmed.startsWith("mgtheme://v1/")) return null
        val payload = trimmed.removePrefix("mgtheme://v1/")
        val bytes = runCatching {
            Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP)
        }.getOrElse {
            runCatching { java.util.Base64.getUrlDecoder().decode(payload) }.getOrNull()
        } ?: return null
        return parseJson(String(bytes, Charsets.UTF_8))
    }
}
