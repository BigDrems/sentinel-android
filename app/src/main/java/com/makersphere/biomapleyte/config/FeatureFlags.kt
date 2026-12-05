package com.makersphere.biomapleyte.config

/**
 * Switches for parts of the app that exist in code but are turned off.
 * The code behind a switch stays in place, so turning it back on is a one-line change.
 */
object FeatureFlags {

    /**
     * Community features: the Feed, the Weekly league (Leaderboard), "Ask the community",
     * and agreeing with or suggesting other people's IDs.
     *
     * Off, because they conflict with sentinel-specs/analysis/business-logic-v1.1.md:
     * - "No per-user trails": no public contributor profile, contributor filter, or
     *   per-person history. Feeds, rankings and "Following" are exactly that.
     * - "Android is Contributor-only": identifying other people's sightings is Reviewer
     *   work, done on Web.
     * - "Deferred: Android Explore tab": browsing other people's Observations waits.
     */
    const val COMMUNITY_ENABLED = false
}
