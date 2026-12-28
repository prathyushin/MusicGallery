package com.prathyushin.musicgallery.radio

import com.prathyushin.musicgallery.data.UserRegion
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class FestivalScope {
    INTERNATIONAL,
    INDIA,
    KERALA
}

data class FestivalEvent(
    val id: String,
    val title: String,
    val poeticHeadline: String,
    val greeting: String,
    val scope: FestivalScope,
    val mappedSeason: ActiveSeason,
    val mixTitle: String,
    val mixSubtitle: String,
    val discoveryQueries: List<String>,
    val localMatchKeywords: List<String>
)

/**
 * Dedicated Festival & Cultural Calendar Environment for MusicGallery.
 *
 * Tracks major Indian, Kerala, and International festivals with exact multi-year lunar/solar
 * dates (2025–2030) and pairs every celebration with curated music discovery queries
 * (e.g. Carol of the Bells & carols for Christmas, Malayalam Onam songs for Onam).
 */
object FestivalCalendarEngine {

    val CHRISTMAS = FestivalEvent(
        id = "christmas",
        title = "Christmas",
        poeticHeadline = "Christmas glow",
        greeting = "Merry Christmas",
        scope = FestivalScope.INTERNATIONAL,
        mappedSeason = ActiveSeason.CHRISTMAS,
        mixTitle = "Christmas Carols & Classics",
        mixSubtitle = "Carol of the Bells, winter classics & warm acoustic carols",
        discoveryQueries = listOf(
            "Carol of the Bells",
            "Christmas carols instrumental",
            "Silent Night Jingle Bells acoustic"
        ),
        localMatchKeywords = listOf(
            "carol of the bells", "christmas", "xmas", "jingle bells", "silent night",
            "carol", "noel", "santa", "winter wonderland", "feliz navidad", "last christmas"
        )
    )

    val NEW_YEAR = FestivalEvent(
        id = "new_year",
        title = "New Year",
        poeticHeadline = "New beginnings",
        greeting = "Happy New Year",
        scope = FestivalScope.INTERNATIONAL,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "New Year Celebration",
        mixSubtitle = "Upbeat anthems & fresh tracks to start the year",
        discoveryQueries = listOf(
            "New Year party hits",
            "New Year celebration upbeat music"
        ),
        localMatchKeywords = listOf("new year", "auld lang syne", "celebration", "party anthem")
    )

    val VALENTINES_DAY = FestivalEvent(
        id = "valentines_day",
        title = "Valentine's Day",
        poeticHeadline = "Warm melodies",
        greeting = "Happy Valentine's Day",
        scope = FestivalScope.INTERNATIONAL,
        mappedSeason = ActiveSeason.SPRING,
        mixTitle = "Love & Acoustic Ballads",
        mixSubtitle = "Timeless romantic melodies & soft acoustic songs",
        discoveryQueries = listOf(
            "romantic acoustic love songs",
            "Malayalam romantic melody hits"
        ),
        localMatchKeywords = listOf("valentine", "love", "romance", "premam", "pranayam", "ishq")
    )

    val WORLD_MUSIC_DAY = FestivalEvent(
        id = "world_music_day",
        title = "World Music Day",
        poeticHeadline = "World Music",
        greeting = "Happy World Music Day",
        scope = FestivalScope.INTERNATIONAL,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "World Music Day Icons",
        mixSubtitle = "Timeless global classics, instrumentals & masterworks",
        discoveryQueries = listOf(
            "iconic classic instrumental masterpieces",
            "world music celebration acoustics"
        ),
        localMatchKeywords = listOf("symphony", "orchestra", "acoustic", "unplugged", "classic")
    )

    val HALLOWEEN = FestivalEvent(
        id = "halloween",
        title = "Halloween",
        poeticHeadline = "Midnight shadows",
        greeting = "Happy Halloween",
        scope = FestivalScope.INTERNATIONAL,
        mappedSeason = ActiveSeason.AUTUMN,
        mixTitle = "Halloween & Dark Synth",
        mixSubtitle = "Eerie cinema scores, gothic strings & dark synthwave",
        discoveryQueries = listOf(
            "Halloween spooky instrumental soundtrack",
            "dark synthwave gothic music"
        ),
        localMatchKeywords = listOf("halloween", "spooky", "thriller", "ghost", "phantom", "haunted")
    )

    val PONGAL_SANKRANTI = FestivalEvent(
        id = "pongal_sankranti",
        title = "Pongal & Sankranti",
        poeticHeadline = "Harvest morning",
        greeting = "Happy Pongal & Sankranti",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "Harvest Festival Melodies",
        mixSubtitle = "Joyful South Indian folk, nadaswaram & festive classics",
        discoveryQueries = listOf(
            "Pongal festive Tamil songs",
            "Makar Sankranti folk instrumental"
        ),
        localMatchKeywords = listOf("pongal", "sankranti", "harvest", "thai pongal")
    )

    val REPUBLIC_DAY = FestivalEvent(
        id = "republic_day",
        title = "Republic Day",
        poeticHeadline = "Tricolor morning",
        greeting = "Happy Republic Day",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "Patriotic & Classical India",
        mixSubtitle = "Vande Mataram, Indian classical & inspiring anthems",
        discoveryQueries = listOf(
            "Vande Mataram A R Rahman",
            "Indian patriotic instrumental songs"
        ),
        localMatchKeywords = listOf("vande mataram", "maa tujhe salaam", "desh", "bharat", "patriotic")
    )

    val HOLI = FestivalEvent(
        id = "holi",
        title = "Holi",
        poeticHeadline = "Colors of Holi",
        greeting = "Happy Holi",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.SPRING,
        mixTitle = "Holi Colors & Beats",
        mixSubtitle = "High-energy festive anthems & vibrant celebration tracks",
        discoveryQueries = listOf(
            "Holi Bollywood festive songs",
            "Rang Barse Balam Pichkari Holi"
        ),
        localMatchKeywords = listOf("holi", "rang barse", "balam pichkari", "gulal", "holiya")
    )

    val EID_UL_FITR = FestivalEvent(
        id = "eid_ul_fitr",
        title = "Eid-ul-Fitr",
        poeticHeadline = "Crescent glow",
        greeting = "Eid Mubarak",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "Eid Sufi & Festive Classics",
        mixSubtitle = "Soulful Qawwali, Mappila melodies & warm celebrations",
        discoveryQueries = listOf(
            "Eid Mubarak Sufi Qawwali songs",
            "Malayalam Mappila songs festive"
        ),
        localMatchKeywords = listOf("eid", "mubarak", "qawwali", "sufi", "mappila", "chand", "kun faya")
    )

    val VISHU = FestivalEvent(
        id = "vishu",
        title = "Vishu",
        poeticHeadline = "Vishu dawn",
        greeting = "Happy Vishu",
        scope = FestivalScope.KERALA,
        mappedSeason = ActiveSeason.VISHU,
        mixTitle = "Vishu Morning Melodies",
        mixSubtitle = "Golden kanikonna mornings, flute & Malayalam classics",
        discoveryQueries = listOf(
            "Vishu Malayalam songs",
            "Malayalam morning flute classical"
        ),
        localMatchKeywords = listOf("vishu", "kanikonna", "vishukkani", "konna", "suprabhatham")
    )

    val EID_UL_ADHA = FestivalEvent(
        id = "eid_ul_adha",
        title = "Eid-ul-Adha",
        poeticHeadline = "Peaceful Eid",
        greeting = "Eid Mubarak",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "Eid Sufi & Melodies",
        mixSubtitle = "Warm Qawwali, acoustic Sufi & Malayalam Mappila tracks",
        discoveryQueries = listOf(
            "Sufi Qawwali peaceful songs",
            "Eid festive acoustic melodies"
        ),
        localMatchKeywords = listOf("eid", "mubarak", "sufi", "qawwali", "mappila")
    )

    val INDEPENDENCE_DAY = FestivalEvent(
        id = "independence_day",
        title = "Independence Day",
        poeticHeadline = "Freedom morning",
        greeting = "Happy Independence Day",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "Spirit of India",
        mixSubtitle = "Inspiring Indian anthems & timeless classical fusion",
        discoveryQueries = listOf(
            "Maa Tujhe Salaam Vande Mataram",
            "Indian independence day songs"
        ),
        localMatchKeywords = listOf("vande mataram", "maa tujhe salaam", "desh", "azaadi", "india")
    )

    val ONAM = FestivalEvent(
        id = "onam",
        title = "Onam",
        poeticHeadline = "Onam morning",
        greeting = "Happy Onam",
        scope = FestivalScope.KERALA,
        mappedSeason = ActiveSeason.ONAM,
        mixTitle = "Onam Special Malayalam",
        mixSubtitle = "Thiruvonappulari, Poovili & timeless Malayalam festive hits",
        discoveryQueries = listOf(
            "Onam Malayalam songs",
            "Thiruvonappulari Poovili Onam hits",
            "Malayalam Onam festival melodies"
        ),
        localMatchKeywords = listOf(
            "onam", "thiruvonam", "thiruvonappulari", "poovili", "maveli",
            "onappattu", "athapookkalam", "pookkalam", "uthraadam"
        )
    )

    val GANESH_CHATURTHI = FestivalEvent(
        id = "ganesh_chaturthi",
        title = "Ganesh Chaturthi",
        poeticHeadline = "Festive drums",
        greeting = "Happy Ganesh Chaturthi",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "Ganesh Chaturthi Festive Mix",
        mixSubtitle = "Devotional rhythms, dhol percussion & classical tracks",
        discoveryQueries = listOf(
            "Ganesh Chaturthi devotional festive songs",
            "Deva Shree Ganesha instrumental"
        ),
        localMatchKeywords = listOf("ganesha", "ganpati", "vinayaka", "bappa", "shree ganesh")
    )

    val NAVRATRI_DUSSEHRA = FestivalEvent(
        id = "navratri_dussehra",
        title = "Navratri & Dussehra",
        poeticHeadline = "Navratri rhythm",
        greeting = "Happy Navratri",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "Navratri Garba & Classical",
        mixSubtitle = "Energetic Garba beats, Vijayadashami & classical ragas",
        discoveryQueries = listOf(
            "Navratri Garba festive songs",
            "Indian classical instrumental Navratri"
        ),
        localMatchKeywords = listOf("navratri", "garba", "dandiya", "dussehra", "vijayadashami", "devi")
    )

    val DIWALI = FestivalEvent(
        id = "diwali",
        title = "Diwali",
        poeticHeadline = "Festival of lights",
        greeting = "Happy Diwali",
        scope = FestivalScope.INDIA,
        mappedSeason = ActiveSeason.FESTIVE,
        mixTitle = "Diwali Lights & Celebration",
        mixSubtitle = "Radiant festive tracks, sitar fusion & Bollywood classics",
        discoveryQueries = listOf(
            "Diwali festive Hindi songs",
            "Diwali celebration instrumental sitar"
        ),
        localMatchKeywords = listOf("diwali", "deepavali", "deepam", "lights", "festive")
    )

    /**
     * Determines whether Indian & Kerala festivals should be active.
     * Auto-detects India via UserRegion, device Locale, or Asia/Kolkata timezone so Indian users
     * never miss festivals even before GPS/weather finishes loading.
     */
    fun shouldIncludeIndianFestivals(
        region: UserRegion = UserRegion.GLOBAL,
        localeCountry: String = Locale.getDefault().country,
        timeZoneId: String = TimeZone.getDefault().id
    ): Boolean {
        if (region == UserRegion.INDIA_KERALA) return true
        if (localeCountry.equals("IN", ignoreCase = true)) return true
        if (timeZoneId.equals("Asia/Kolkata", ignoreCase = true) ||
            timeZoneId.equals("Asia/Calcutta", ignoreCase = true)
        ) {
            return true
        }
        return false
    }

    /**
     * Resolves the active festival for a given calendar date (if any).
     * Returns null on ordinary non-festival days.
     */
    fun resolveActiveFestival(
        now: Calendar = Calendar.getInstance(),
        includeIndianFestivals: Boolean = shouldIncludeIndianFestivals()
    ): FestivalEvent? {
        return resolveActiveFestivalForDate(
            year = now.get(Calendar.YEAR),
            month = now.get(Calendar.MONTH) + 1,
            day = now.get(Calendar.DAY_OF_MONTH),
            includeIndianFestivals = includeIndianFestivals
        )
    }

    fun resolveActiveFestivalForDate(
        year: Int,
        month: Int,
        day: Int,
        includeIndianFestivals: Boolean
    ): FestivalEvent? {
        // 1. Major International Festivals (always active)
        if (month == 12 && day in 20..26) return CHRISTMAS
        if ((month == 12 && day == 31) || (month == 1 && day in 1..2)) return NEW_YEAR
        if (month == 2 && day == 14) return VALENTINES_DAY
        if (month == 6 && day == 21) return WORLD_MUSIC_DAY
        if (month == 10 && day in 30..31) return HALLOWEEN

        if (!includeIndianFestivals) return null

        // 2. Major Indian & Kerala Festivals (exact multi-year solar + lunar tables 2025–2030)
        if (month == 1 && day in 14..15) return PONGAL_SANKRANTI
        if (month == 1 && day == 26) return REPUBLIC_DAY
        if (month == 4 && day in 14..15) return VISHU
        if (month == 8 && day == 15) return INDEPENDENCE_DAY

        // Holi
        val isHoli = when (year) {
            2025 -> month == 3 && day in 13..14
            2026 -> month == 3 && day in 3..4
            2027 -> month == 3 && day in 21..22
            2028 -> month == 3 && day in 10..11
            2029 -> (month == 2 && day == 28) || (month == 3 && day == 1)
            2030 -> month == 3 && day in 19..20
            else -> month == 3 && day in 14..15
        }
        if (isHoli) return HOLI

        // Eid-ul-Fitr
        val isEidFitr = when (year) {
            2025 -> month == 3 && day in 30..31
            2026 -> month == 3 && day in 20..21
            2027 -> month == 3 && day in 9..10
            2028 -> month == 2 && day in 26..27
            2029 -> month == 2 && day in 14..15
            2030 -> month == 2 && day in 4..5
            else -> false
        }
        if (isEidFitr) return EID_UL_FITR

        // Eid-ul-Adha
        val isEidAdha = when (year) {
            2025 -> month == 6 && day in 6..7
            2026 -> month == 5 && day in 27..28
            2027 -> month == 5 && day in 16..17
            2028 -> month == 5 && day in 5..6
            2029 -> month == 4 && day in 24..25
            2030 -> month == 4 && day in 13..14
            else -> false
        }
        if (isEidAdha) return EID_UL_ADHA

        // Onam (Uthradam through Avittam)
        val isOnam = when (year) {
            2025 -> month == 9 && day in 4..7
            2026 -> month == 8 && day in 24..28
            2027 -> month == 9 && day in 10..14
            2028 -> (month == 8 && day in 30..31) || (month == 9 && day in 1..3)
            2029 -> month == 8 && day in 20..24
            2030 -> month == 9 && day in 8..12
            else -> month == 8 && day in 25..31
        }
        if (isOnam) return ONAM

        // Ganesh Chaturthi
        val isGaneshChaturthi = when (year) {
            2025 -> month == 8 && day == 27
            2026 -> month == 9 && day == 14
            2027 -> month == 9 && day == 4
            2028 -> month == 8 && day == 23
            2029 -> month == 9 && day == 11
            2030 -> month == 9 && day == 1
            else -> false
        }
        if (isGaneshChaturthi) return GANESH_CHATURTHI

        // Diwali (takes priority over autumn overlap)
        val isDiwali = when (year) {
            2025 -> month == 10 && day in 19..21
            2026 -> month == 11 && day in 7..9
            2027 -> month == 10 && day in 28..30
            2028 -> month == 10 && day in 16..18
            2029 -> month == 11 && day in 4..6
            2030 -> month == 10 && day in 25..27
            else -> month == 11 && day in 1..3
        }
        if (isDiwali) return DIWALI

        // Navratri & Dussehra
        val isNavratri = when (year) {
            2025 -> (month == 9 && day >= 22) || (month == 10 && day <= 2)
            2026 -> month == 10 && day in 11..20
            2027 -> (month == 9 && day == 30) || (month == 10 && day in 1..9)
            2028 -> month == 9 && day in 19..28
            2029 -> month == 10 && day in 8..17
            2030 -> (month == 9 && day >= 27) || (month == 10 && day <= 6)
            else -> false
        }
        if (isNavratri) return NAVRATRI_DUSSEHRA

        return null
    }

    /**
     * Finds tracks in the user's local library that match the active festival's keywords.
     */
    fun matchLocalFestivalTracks(
        localTracks: List<Track>,
        festival: FestivalEvent,
        limit: Int = 12
    ): List<Track> {
        if (localTracks.isEmpty() || festival.localMatchKeywords.isEmpty()) return emptyList()
        return localTracks
            .asSequence()
            .filter { track ->
                val haystack = "${track.title} ${track.artist} ${track.album}".lowercase(Locale.ROOT)
                festival.localMatchKeywords.any { kw -> haystack.contains(kw) }
            }
            .distinctBy { it.id }
            .take(limit)
            .toList()
    }
}
