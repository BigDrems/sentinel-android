package com.makersphere.biomapleyte.config

import com.makersphere.biomapleyte.BuildConfig

/**
 * The app's public settings for sign-in (A1). They come from gradle.properties (`biomap.*`),
 * are checked by app/build.gradle.kts, and reach the code only through here, so no screen
 * or class holds a URL or key of its own. None of them is a secret.
 */
object AppConfig {
    /** Supabase project, for sign-in only (`/auth/v1`). The app never reads tables directly. */
    val supabaseUrl: String = BuildConfig.SUPABASE_URL

    /** Supabase's publishable key: public by design; sent as the `apikey` header to `/auth/v1`. */
    val supabasePublishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY

    /** The Google Cloud Web OAuth client ID: Credential Manager's serverClientId. */
    val googleWebClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID

    /** BioMap Leyte API (sentinel-api), without a trailing slash. Blank = not set up in this build. */
    val apiBaseUrl: String = BuildConfig.API_BASE_URL

    /** Public web app, used to open the Privacy Notice. Blank = not set up in this build. */
    val webBaseUrl: String = BuildConfig.WEB_BASE_URL

    /**
     * Whether this build can sign anyone in. Without the API, consent can't be recorded; without
     * the web app, the Privacy Notice can't be opened. In both cases the sign-in button stays
     * disabled rather than half-signing someone in.
     */
    val signInAvailable: Boolean
        get() = isSignInAvailable(supabaseUrl, supabasePublishableKey, googleWebClientId, apiBaseUrl, webBaseUrl)

    /** The license Contributors accept, shown on the Consent screen. A fixed public URL. */
    const val LICENSE_URL = "https://creativecommons.org/licenses/by-nc/4.0/"

    internal fun isSignInAvailable(vararg settings: String): Boolean = settings.all { it.isNotBlank() }
}
