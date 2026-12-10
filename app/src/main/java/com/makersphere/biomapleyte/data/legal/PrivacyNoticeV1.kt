package com.makersphere.biomapleyte.data.legal

/*
 * BioMap Leyte Privacy Notice, version 1.0, shown inside the app (owner decision A1 "option A",
 * 2026-12-10) because the web app is not deployed yet.
 *
 * COPIED WORD FOR WORD from sentinel-web at commit 0784659:
 *   app/pages/privacy.vue (the text), app/data/compliance.ts (COMPLIANCE_META and the tables),
 *   app/layouts/compliance.vue (title, effective date, version, operator).
 * Do not edit or reword this text here. Change it in sentinel-web, then copy it again and bump
 * [PrivacyNoticeV1.VERSION] to match `public.privacy_notice`. PrivacyNoticeTextTest compares this
 * file with sentinel-web when that repository sits next to this one.
 *
 * Left out on purpose (developer notes, listed in sentinel-specs/planning/android-a1-record.md):
 * the introduction to section 2 and the Supabase row's note. The opening callout's second
 * sentence (what "Active now" / "On launch" mean) was put back on the owner's request.
 * Links to web pages are kept as their plain text.
 *
 * Markup: **bold** and `code`, as on the web page. Nothing else.
 */

/** One part of the notice, in reading order. */
sealed interface NoticeBlock {
    data class Callout(val title: String, val text: String) : NoticeBlock
    data class Heading(val text: String) : NoticeBlock
    data class Paragraph(val text: String) : NoticeBlock
    data class Bullets(val items: List<String>) : NoticeBlock

    /** A web table shown as one card per row: [titleLabel] is the first column's header. */
    data class Table(val titleLabel: String, val rows: List<NoticeRow>) : NoticeBlock
}

/** One table row: [title] (first column), [status] ("Active now" / "On launch"), then labeled columns. */
data class NoticeRow(val title: String, val titleIsCode: Boolean, val status: String, val columns: List<Pair<String, List<String>>>)

object PrivacyNoticeV1 {
    /** Must equal `privacy_notice.version` from `GET /v1/privacy-notice`, or Consent is blocked. */
    const val VERSION = "1.0"

    const val TITLE = "Privacy Notice"
    const val EFFECTIVE = "Effective November 1, 2026"
    const val VERSION_LINE = "Version 1.0"
    const val OPERATOR = "Operated by Makersphere"

    // COMPLIANCE_META values used inside the text.
    private const val APP_NAME = "BioMap Leyte"
    private const val APP_URL = "https://biomap-leyte.vercel.app"
    private const val OPERATOR_NAME = "Makersphere"
    private const val CONTACT_EMAIL = "privacy@makersphere.ph"
    private const val CONTACT_LABEL = "Data Protection Contact (Makersphere)"
    private const val GOVERNING_LAW = "Republic Act No. 10173 (Philippine Data Privacy Act of 2012)"
    private const val CONTENT_LICENSE = "Creative Commons Attribution-NonCommercial 4.0 International (CC BY-NC 4.0)"

    private const val ACTIVE = "Active now"
    private const val PLANNED = "On launch"

    private fun server(source: String, status: String, fields: String, purpose: String, retention: String) =
        NoticeRow(source, titleIsCode = true, status, listOf("Data Recorded" to listOf(fields), "Purpose & Retention" to listOf(purpose, "**Retention:** $retention")))

    private fun storage(key: String, mechanism: String, status: String, purpose: String) =
        NoticeRow(key, titleIsCode = true, status, listOf("Mechanism" to listOf(mechanism), "Purpose" to listOf(purpose)))

    private fun processor(name: String, status: String, role: String, shared: List<String>) =
        NoticeRow(name, titleIsCode = false, status, listOf("Role" to listOf(role), "Data Shared & Safeguards" to shared))

    /** compliance.ts SERVER_RECORDED_DATA, in order. */
    val serverRecordedData = listOf(
        server(
            "Vercel Runtime & Edge Infrastructure", ACTIVE,
            "Standard HTTP delivery metadata required to serve prerendered pages and /api/health.",
            "Serving the web application and protecting infrastructure reliability. Application logs exclude IP addresses, request bodies, and auth tokens.",
            "Expires automatically under Vercel Hobby default log retention.",
        ),
        server(
            "auth.users & public.profile", ACTIVE,
            "Google account identity (in Supabase Auth only — email is never copied to public.profile), display_name (pre-filled from Google given name), role, public_attribution_enabled, and Contributor Consent timestamps (consent_notice_uuid, consent_given_at, license_accepted_at).",
            "Authenticating Contributors, Reviewers, and Administrators via Supabase Auth (active now) and enforcing informed Contributor Consent before any submission.",
            "Kept while the account is active; hard-deleted upon Erasure request.",
        ),
        server(
            "public.observation", PLANNED,
            "Client-minted uuid, wildlife_category, observed_at (published at date-only precision), field notes (description, habitat_notes, behavior_notes), exact_location, trigger-computed public_location (~5 km grid centroid for Sensitive Records), sensitivity flag, status, and server-stamped created_by / claimed_by.",
            "Recording, validating, and publishing Leyte wildlife observations with location protection by default.",
            "Approved Observations are kept indefinitely. Rejected and withdrawn Observations are hard-deleted automatically after 90 days.",
        ),
        server(
            "public.observation_media & Private Storage Bucket", PLANNED,
            "Photo files (JPEG, PNG, WebP up to 10 MB) stored under uploader-anonymous paths (observations/<media uuid>), caption, file_size, and exif_stripped_at timestamp. EXIF and GPS metadata are stripped server-side; served via short-lived signed URLs.",
            "Providing photographic evidence for Reviewer verification and public wildlife records without exposing device metadata.",
            "Unattached uploads are hard-deleted after 24 hours. Media for rejected/withdrawn Observations are hard-deleted after 90 days. Approved media stay with approved Observations.",
        ),
        server(
            "public.ai_analysis", PLANNED,
            "Provider (gemini), model (gemini-2.5-flash), structured_result, status, and error_message.",
            "Offering unverified, non-public species suggestions to the submitting Contributor and Reviewers.",
            "Hard-deleted with rejected/withdrawn Observations after 90 days or on Erasure of unapproved Observations.",
        ),
        server(
            "public.review_event", PLANNED,
            "Immutable review actions (claim, unclaim, approve, reject, request_changes, flag/unflag sensitive), optional reason, corrections, and Reviewer identifier.",
            "Maintaining scientific validation accountability.",
            "Hard-deleted with rejected/withdrawn Observations after 90 days; Reviewer link set to NULL on Erasure.",
        ),
        server(
            "public.audit_log", PLANNED,
            "Immutable actor, action, entity_type, entity_uuid, and created_at. Never stores Observation content.",
            "Security auditing and administrative accountability.",
            "Automatically hard-deleted after 1 year; actor link set to NULL on Erasure.",
        ),
        server(
            "public.cookie_consent (future)", PLANNED,
            "Cookie Consent version, preference flags, and decision timestamp.",
            "Recording verifiable Cookie Consent choices server-side once the backend endpoint is available.",
            "Not yet active; currently stored only in browser localStorage.",
        ),
    )

    /** compliance.ts BROWSER_STORAGE_INVENTORY, in order. */
    val browserStorage = listOf(
        storage(
            "biomap_cookie_consent", "localStorage", ACTIVE,
            "Stores your Cookie Consent record (policy version, Strictly Necessary flag, optional Preferences choice, and decision timestamp) so the one-time notice does not reappear on every visit.",
        ),
        storage(
            "sb-<project-ref>-auth-token", "localStorage", ACTIVE,
            "Used by Supabase Auth after Google Sign-In (PKCE) to maintain your authenticated Contributor, Reviewer, or Administrator session and attach Bearer JWTs to BioMap Leyte API requests.",
        ),
        storage(
            "sb-<project-ref>-auth-token-code-verifier", "localStorage", ACTIVE,
            "Temporary PKCE code verifier written by Supabase Auth during the Google Sign-In redirect handshake to protect the OAuth callback exchange.",
        ),
    )

    /** compliance.ts THIRD_PARTY_PROCESSORS, in order. The Supabase row's note is left out (developer note). */
    val processors = listOf(
        processor(
            "Vercel Inc.", ACTIVE, "Web & API Hosting (Hobby plan)",
            listOf("HTTP requests for prerendered pages and lightweight API routes (/api/health).", "No analytics or Vercel Web Analytics scripts are enabled."),
        ),
        processor(
            "Supabase Inc.", ACTIVE, "Managed Auth (PKCE + Bearer JWTs), PostgreSQL (PostGIS + RLS), and Private Object Storage",
            listOf("OAuth session tokens and account identity now; account profiles, Contributor Consent records, wildlife Observations, stripped photos, and Audit Logs as API endpoints connect."),
        ),
        processor(
            "Google LLC (Google Sign-In / OAuth)", ACTIVE, "Identity Provider for Contributor, Reviewer, and Administrator sign-in",
            listOf(
                "OAuth authentication tokens, email address (kept in Supabase Auth only), and Google given name for initial display_name.",
                "Public Visitors do not sign in and do not interact with Google Sign-In. Public registration is strictly Google-only.",
            ),
        ),
        processor(
            "OpenStreetMap Foundation (Tile Servers)", ACTIVE, "Interactive Map Raster Tiles for Leaflet location pickers and wildlife maps",
            listOf(
                "Browser IP address and standard HTTP request headers sent when loading OpenStreetMap raster map tiles.",
                "No OpenStreetMap cookies or tracking scripts are set by BioMap Leyte. Tile requests occur only on pages displaying an interactive map (such as /explore and /submit).",
            ),
        ),
        processor(
            "Google LLC (Gemini 2.5 Flash)", PLANNED, "AI-Assisted Species Suggestion (decision support only)",
            listOf(
                "Observation photo and notes submitted by signed-in Contributors for unverified species suggestions.",
                "AI output is never public, is always labeled \"AI-assisted suggestion — not verified\", and never decides approval.",
            ),
        ),
    )

    /** privacy.vue, in order. */
    val blocks: List<NoticeBlock> = listOf(
        NoticeBlock.Callout(
            "Truthful Scope of This Notice",
            "This Privacy Notice applies to **$APP_NAME** (`$APP_URL`), operated by **$OPERATOR_NAME** under $GOVERNING_LAW. " +
                "Items labeled $ACTIVE operate in the live web application today; items labeled $PLANNED reflect our verified database " +
                "schema (`v1.0.0.sql`) and business logic and will activate as observation submissions and backend endpoints go live.",
        ),
        NoticeBlock.Heading("1. Who We Are & Data Protection Contact"),
        NoticeBlock.Paragraph(
            "$APP_NAME is a privacy-first wildlife observation platform for Leyte. You can browse public pages — including /explore and this Privacy Notice — as a Public Visitor without signing in.",
        ),
        NoticeBlock.Paragraph(
            "For questions or data-subject requests (access, correction, or erasure), contact our **$CONTACT_LABEL** at $CONTACT_EMAIL.",
        ),
        NoticeBlock.Heading("2. What the Server Records"),
        NoticeBlock.Table("Table / Source", serverRecordedData),
        NoticeBlock.Heading("3. Browser Storage Keys"),
        NoticeBlock.Paragraph(
            "We do not use advertising cookies, analytics trackers, or third-party font CDNs. The complete list of browser storage keys is also maintained on our Cookie Policy:",
        ),
        NoticeBlock.Table("Key", browserStorage),
        NoticeBlock.Heading("4. Privacy & Location Protection by Design"),
        NoticeBlock.Bullets(
            listOf(
                "**Sensitive Records (~5 km grid):** Any Observation marked sensitive by a Contributor, Reviewer, or taxon default publishes only a deterministic `0.045°` (~5 km) grid centroid as its Public Location. Public endpoints never return the Exact Location or AI Analysis output.",
                "**EXIF/GPS Stripping & Signed Media URLs:** Uploaded photos have EXIF and GPS metadata stripped server-side, are stored in a private bucket under uploader-anonymous paths (`observations/<media uuid>`), and are served only through short-lived signed URLs.",
                "**No Per-User Trails:** Public records display only a Contributor’s chosen display name (or “Anonymous Contributor”), never an account ID, email, or per-person profile. Observation timestamps are published at date-only precision. Reviewers see Contributors by display name only.",
                "**Small-Count Suppression:** There are no public aggregate statistics. In Administrator reports and CSV exports, any breakdown count below 5 is suppressed as `<5`.",
                "**Foreground Capture Only (Android):** When the Android field app launches, GPS location is read only at observation capture time — never in the background.",
                "**No Data Resale:** Personal data and wildlife records are never sold. Approved Observations are published under $CONTENT_LICENSE, which forbids commercial reuse; any future resale would require a separate, explicit opt-in.",
            ),
        ),
        NoticeBlock.Heading("5. Automated Retention & Purge Schedule"),
        NoticeBlock.Bullets(
            listOf(
                "**Unattached media uploads:** hard-deleted after **24 hours**.",
                "**Rejected and withdrawn Observations:** hard-deleted after **90 days** together with their media, AI Analysis, and Review Events.",
                "**Audit Logs:** hard-deleted after **1 year** (and store actor, action, and entity identifiers only — never Observation content).",
                "**Approved Observations:** retained indefinitely as part of Leyte’s public biodiversity record.",
                "**Application logs:** exclude IP addresses, request bodies, and tokens, and expire under the host’s default retention policy.",
            ),
        ),
        NoticeBlock.Heading("6. Third-Party Processors"),
        NoticeBlock.Table("Third Party", processors),
        NoticeBlock.Heading("7. Your Rights Under RA 10173"),
        NoticeBlock.Paragraph(
            "Under $GOVERNING_LAW, you have the right to be informed, to access your personal data, to request correction of inaccurate information, to withdraw consent, and to request erasure of your personal data.",
        ),
        NoticeBlock.Paragraph(
            "To exercise your rights of access or correction, email $CONTACT_EMAIL. To request account and data erasure, see our Data Deletion page for exact rules and a prefilled request button.",
        ),
    )
}
