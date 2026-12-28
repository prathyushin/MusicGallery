package com.prathyushin.musicgallery.data

enum class LegalPart(val tabLabel: String) {
    ALL("All"),
    PRIVACY_POLICY("Privacy Policy"),
    TERMS_OF_SERVICE("Terms of Service")
}

data class LegalSection(
    val part: LegalPart,
    val title: String,
    val body: String,
    val bullets: List<Pair<String, String>> = emptyList()
)

/**
 * Bundled offline copy of the official Music Gallery Comprehensive Legal Agreement
 * (Privacy Policy, End User License Agreement & Terms of Service) displayed in
 * Settings -> Privacy Policy & Terms so every user can read it inside the app.
 */
object LegalAgreementContent {
    const val DOCUMENT_TITLE = "COMPREHENSIVE LEGAL AGREEMENT"
    const val DOCUMENT_SUBTITLE = "Privacy Policy, End User License Agreement & Terms of Service"
    const val EFFECTIVE_DATE = "December 24, 2026"
    const val DEVELOPER = "Prathyush (prathyushin)"
    const val APPLICATION_COVERED = "Music Gallery (Android Application, Podcast Studio, Source Code & Associated Components)"
    const val REPOSITORY_URL = "https://github.com/prathyushin/MusicGallery"

    val privacySections: List<LegalSection> = listOf(
        LegalSection(
            part = LegalPart.PRIVACY_POLICY,
            title = "1. Core Privacy Philosophy & Offline Architecture",
            body = "Music Gallery is engineered with a strict offline-first architecture prioritizing maximum user data privacy, autonomy, and information security. The Developer adheres strictly to principles of data minimization and purpose limitation. Under no circumstances does the Application collect, harvest, profile, monetise, sell, or share personal user data for commercial, advertising, behavioral tracking, or analytical purposes.",
            bullets = listOf(
                "1.1 Complete Absence of Account & Server Infrastructure" to
                    "The Application operates entirely without user registration, account creation, remote authentication tokens, cloud profile management systems, or centralized backend servers.",
                "1.2 Absolute Elimination of Telemetry & Ad Frameworks" to
                    "The Application codebase contains zero third-party software development kits (SDKs), telemetry hooks, analytics trackers, behavioral profiling engines, dynamic ad networks, or third-party crash reporting suites.",
                "1.3 Strict On-Device Execution & Processing" to
                    "All audio processing, DSP signal analysis, acoustic fingerprinting, playback histories, recaps, EQ modifications, and listening analytics are computed exclusively on local physical hardware."
            )
        ),
        LegalSection(
            part = LegalPart.PRIVACY_POLICY,
            title = "2.1 Local Storage & System Permissions",
            body = "Permissions are used strictly on-device for your personal music library.",
            bullets = listOf(
                "Scope of Permissions" to
                    "To index local media files, the Application requests standard operating system storage permissions, specifically READ_MEDIA_AUDIO (Android 13+) or READ_EXTERNAL_STORAGE (Android 12 and legacy versions).",
                "Legal & Functional Purpose" to
                    "Permissions are requested and utilized strictly to query local device file systems, parse audio metadata, render track information, extract embedded artwork, and perform user-directed audio playback operations.",
                "On-Device Storage Model" to
                    "File paths, ID3/VORBIS metadata tags, playlists, custom equalizer presets, and listening preferences are stored strictly inside an encrypted local SQLite database instance. No storage contents ever leave the device."
            )
        ),
        LegalSection(
            part = LegalPart.PRIVACY_POLICY,
            title = "2.2 Network Interactivity & Third-Party Services",
            body = "The INTERNET permission is asserted exclusively to execute user-initiated, client-side network queries. The Application does not maintain proprietary API servers. Third-party endpoint interactions are detailed below:",
            bullets = listOf(
                "LRCLIB API (Synchronized Lyrics)" to
                    "Transmits non-identifiable, plaintext track title and artist strings to retrieve public lyric data. Retrieved lyrics are saved locally to system cache.",
                "Podcast Studio (RSS Feed Aggregation)" to
                    "Establishes direct HTTP requests to retrieve XML feed files and media streams specified manually and explicitly by the user.",
                "Open-Meteo API (Live Weather Themes)" to
                    "When dynamic atmospheric themes are enabled, coarse location metrics are transmitted to Open-Meteo without registration, user tracking, or persistent identification logging.",
                "GitHub Releases Endpoint (Update Checks)" to
                    "Queries public GitHub REST API endpoints to compare release version numbers and notify users of available software updates.",
                "Coarse Region Hint (Dynamic Explore Ordering)" to
                    "When online Explore is opened, an optional lightweight lookup retrieves only your coarse country and state/region code (cached locally for 7 days) to order Explore languages and charts; IP addresses and GPS coordinates are never stored or logged, and local listening taste automatically takes over."
            )
        ),
        LegalSection(
            part = LegalPart.PRIVACY_POLICY,
            title = "3. User Data Rights, Control & Portability",
            body = "",
            bullets = listOf(
                "Complete Local Autonomy" to
                    "Users retain total and exclusive control over all local application state, cached resources, playlists, metadata edits, and internal app settings.",
                "Data Portability & Backups" to
                    "Users may export app configuration state, playlists, and user preferences into a portable JSON structure for manual data transfer.",
                "Right of Eradication & Deletion" to
                    "Clearing system application data or uninstalling the Application instantly and irrevocably purges all local databases, cached responses, and app configurations."
            )
        ),
        LegalSection(
            part = LegalPart.PRIVACY_POLICY,
            title = "4. Protection of Children’s Privacy",
            body = "The Application complies with the Children’s Online Privacy Protection Act (COPPA), General Data Protection Regulation (GDPR), and applicable global privacy statutes. Because no personally identifiable information (PII) is harvested, processed remotely, or transmitted to remote servers, the Application is entirely safe for use by minors without parental data tracking risk."
        ),
        LegalSection(
            part = LegalPart.PRIVACY_POLICY,
            title = "5. Amendments to Privacy Policy",
            body = "The Data Controller reserves the unconditioned right to modify this Privacy Policy at any time to reflect software changes, statutory obligations, or technical updates. Revised agreements will be published directly to the official GitHub repository."
        )
    )

    val termsSections: List<LegalSection> = listOf(
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "1. Acceptance of Terms & Binding Agreement",
            body = "BY DOWNLOADING, COMPILING, INSTALLING, RUNNING, OR USING MUSIC GALLERY, YOU EXPRESSLY ACKNOWLEDGE, AGREE TO, AND ACCEPT ALL TERMS AND CONDITIONS CONTAINED HEREIN. IF YOU DO NOT AGREE TO THESE TERMS IN THEIR ENTIRETY, YOU ARE EXPRESSLY PROHIBITED FROM ACCESSING OR USING THE APPLICATION AND MUST UNINSTALL IT IMMEDIATELY."
        ),
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "2. License Grant & Intellectual Property Rights",
            body = "Music Gallery is open-source software distributed under the terms of its official repository license available at https://github.com/prathyushin/MusicGallery. All rights, title, interest, copyrights, trademarks, and intellectual property not expressly granted remain the absolute property of the Developer (Prathyush) and respective open-source contributors."
        ),
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "3. User Warranties, Representations & Content Licensing",
            body = "",
            bullets = listOf(
                "3.1 Media Rights Authorization & Warranties" to
                    "You represent and warrant that you own or possess all requisite legal licenses, copyright clearances, authorizations, rights, and permissions for all audio files, artwork, streams, RSS feed URLs, or content accessed, indexed, or played via the Application.",
                "3.2 Absolute Zero-Media Hosting & Content Disclaimer" to
                    "The Application functions solely as an offline media player client. The Developer does not host, store, index, stream, distribute, promote, curate, or pirate copyrighted media files or feeds. The user bears 100% legal responsibility for all media contents parsed by the Application."
            )
        ),
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "4. Indemnification",
            body = "YOU AGREE TO FULLY INDEMNIFY, DEFEND, HOLD HARMLESS, AND RELEASE THE DEVELOPER (PRATHYUSH), CONTRIBUTORS, DISTRIBUTORS, AND AGENTS FROM AND AGAINST ANY AND ALL CLAIMS, LIABILITIES, DAMAGES, LOSSES, DEMANDS, SUITS, JUDGMENTS, FINES, SETTLEMENTS, AND EXPENSES (INCLUDING REASONABLE ATTORNEYS' FEES) ARISING OUT OF OR RELATED TO: (A) YOUR USE OR MISUSE OF THE APPLICATION; (B) ANY INFRINGEMENT OF THIRD-PARTY COPYRIGHTS, TRADEMARKS, OR PRIVACY RIGHTS; OR (C) YOUR VIOLATION OF ANY APPLICABLE STATUTE OR LOCAL LAW."
        ),
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "5. Third-Party Integrations & External Endpoints",
            body = "The Application communicates directly with external, third-party network services (including LRCLIB, Open-Meteo, podcast RSS servers, and GitHub). The Developer exercises zero operational control over external service availability, content accuracy, uptime, or third-party privacy protocols, and explicitly disclaims all liability for third-party interruptions or service deprecation."
        ),
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "6. Absolute Disclaimer of Warranties",
            body = "MUSIC GALLERY IS PROVIDED STRICTLY ON AN \"AS IS\" AND \"AS AVAILABLE\" BASIS, WITHOUT WARRANTIES OF ANY KIND, EITHER EXPRESS, IMPLIED, STATUTORY, OR OTHERWISE. TO THE MAXIMUM EXTENT PERMITTED BY APPLICABLE LAW, THE DEVELOPER EXPRESSLY DISCLAIMS ALL WARRANTIES, INCLUDING BUT NOT LIMITED TO IMPLIED WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE, TITLE, NON-INFRINGEMENT, QUIET ENJOYMENT, SYSTEM INTEGRATION, OPERATIONAL COMPATIBILITY, OR ACCURACY. THE DEVELOPER DOES NOT WARRANT THAT THE APPLICATION WILL BE ERROR-FREE, UNINTERRUPTED, SECURE, ACCURATE, FREE OF VIRUSES OR HARMFUL COMPONENTS, OR COMPATIBLE WITH FUTURE OPERATING SYSTEMS OR HARDWARE DEVICE MODELS."
        ),
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "7. Limitation of Liability",
            body = "TO THE FULLEST EXTENT PERMITTED BY LAW, IN NO EVENT SHALL THE DEVELOPER (PRATHYUSH), AUTHORS, DISTRIBUTORS, OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, CONSEQUENTIAL, PUNITIVE, OR EXEMPLARY DAMAGES (INCLUDING, WITHOUT LIMITATION, DAMAGES FOR LOSS OF DATA, FILE CORRUPTION, SYSTEM FAILURE, HARDWARE DAMAGE, LOST PROFITS, OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE), ARISING IN ANY WAY OUT OF THE USE, COMPILATION, OR INABILITY TO USE THIS APPLICATION, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGES."
        ),
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "8. Governing Law & Dispute Resolution",
            body = "These Terms of Service and Privacy Policy shall be governed by, construed, and enforced in accordance with the laws of the jurisdiction of the Developer, without regard to its conflict of law principles. Any dispute, legal proceeding, or claim arising under these terms shall be submitted exclusively to binding arbitration or competent courts within the Developer's primary jurisdiction."
        ),
        LegalSection(
            part = LegalPart.TERMS_OF_SERVICE,
            title = "9. Official Contact & Governance",
            body = "For privacy requests, technical issue logging, legal notices, or governance communications, please initiate a public issue ticket on the official code repository:",
            bullets = listOf(
                "GitHub Repository" to REPOSITORY_URL,
                "Developer and Data Controller" to DEVELOPER
            )
        )
    )

    val allSections: List<LegalSection> = privacySections + termsSections
}
