package com.makersphere.biomapleyte.data

import androidx.compose.ui.graphics.Color

// Fake data so every screen has something to show.
// Later this gets replaced by real data from sentinel-api (Supabase).

enum class Status(val code: String, val label: String, val threatened: Boolean) {
    CR("CR", "Critically Endangered", true),
    EN("EN", "Endangered", true),
    VU("VU", "Vulnerable", true),
    NT("NT", "Near Threatened", false),
}

enum class SightingState { Verified, NeedsId, Draft, Waiting }

data class Species(
    val id: String,
    val name: String,
    val scientific: String,
    val status: Status,
    val group: String,
    val photo: Color,
    val traits: List<String>,
    val habitat: String,
    val extraTag: String? = null,
)

data class Sighting(
    val id: String,
    val speciesId: String?,
    val title: String,
    val observer: String,
    val initials: String,
    val place: String,
    val time: String,
    val state: SightingState,
    val note: String,
    val count: Int,
    val behavior: String,
    val photo: Color,
    val distance: String = "",
    val comments: Int = 0,
    val confirmations: Int = 0,
    val mine: Boolean = false,
    val lowConfidence: Boolean = false,
)

data class LeagueRow(val rank: Int, val initials: String, val name: String, val place: String, val points: Int, val me: Boolean = false)

object SampleData {
    val species = listOf(
        Species(
            id = "eagle", name = "Philippine Eagle", scientific = "Pithecophaga jefferyi", status = Status.CR,
            group = "Birds", photo = Color(0xFF6E4E33), extraTag = "Endemic · National bird",
            traits = listOf("Long, shaggy brown-and-cream crest", "Blue-grey eyes and a deep, arched bill", "Dark brown back, white underparts"),
            habitat = "Old-growth forest on Luzon, Samar, Leyte and Mindanao.",
        ),
        Species(
            id = "hornbill", name = "Rufous Hornbill", scientific = "Buceros hydrocorax", status = Status.VU,
            group = "Birds", photo = Color(0xFFB5562E), extraTag = "Endemic",
            traits = listOf("Very large hornbill with a big red-orange bill", "Loud, honking calls", "Flies over the forest canopy in pairs or small groups"),
            habitat = "Lowland and mid-mountain forest across the Philippines.",
        ),
        Species(
            id = "pig", name = "Philippine Warty Pig", scientific = "Sus philippensis", status = Status.VU,
            group = "Mammals", photo = Color(0xFF8A6E52), extraTag = "Endemic",
            traits = listOf("Dark, bristly coat", "Warts on the face of adult males", "Often roots along forest edges"),
            habitat = "Forests and forest edges on several Philippine islands, including Leyte.",
        ),
        Species(
            id = "tarsier", name = "Philippine Tarsier", scientific = "Carlito syrichta", status = Status.NT,
            group = "Mammals", photo = Color(0xFF8A9A6A), extraTag = "Endemic",
            traits = listOf("Tiny primate with huge round eyes", "Long thin fingers and tail", "Active at night"),
            habitat = "Forests of Bohol, Samar, Leyte and Mindanao.",
        ),
    )

    val sightings = listOf(
        Sighting(
            id = "s1", speciesId = "pig", title = "Philippine Warty Pig", observer = "Mike U.", initials = "MU",
            place = "Baybay, Leyte", time = "Today, 9:41 AM", state = SightingState.Verified,
            note = "Pair rooting along the forest edge near the stream. Ran uphill when a dog barked.",
            count = 2, behavior = "Foraging", photo = Color(0xFF8A6E52), distance = "1.2 km", confirmations = 2,
        ),
        Sighting(
            id = "s2", speciesId = "hornbill", title = "Rufous Hornbill", observer = "Kurth C.", initials = "KC",
            place = "Mt. Pangasugan", time = "Yesterday", state = SightingState.NeedsId,
            note = "Heard loud honking first, then two flew over the ridge.",
            count = 2, behavior = "Flying", photo = Color(0xFFB5562E), distance = "3.4 km",
        ),
        Sighting(
            id = "f1", speciesId = null, title = "Unknown bird", observer = "Julie L.", initials = "JL",
            place = "Mt. Pangasugan", time = "40 min ago", state = SightingState.NeedsId,
            note = "Large black bird with a pale bill near the ridge trail. Hornbill? Couldn't get closer.",
            count = 1, behavior = "Perched", photo = Color(0xFF5C6B3E), comments = 4,
        ),
        Sighting(
            id = "f2", speciesId = "tarsier", title = "Philippine Tarsier", observer = "Bevis C.", initials = "BC",
            place = "VSU campus", time = "3 h ago", state = SightingState.Verified,
            note = "Clinging to a small tree near the dorm path after dark.",
            count = 1, behavior = "Resting", photo = Color(0xFF8A9A6A), confirmations = 3,
        ),
        // ---- Mike's own field log ----
        Sighting(
            id = "m1", speciesId = null, title = "Unknown frog", observer = "Mike U.", initials = "MU",
            place = "Stream trail", time = "Today, 7:12 AM", state = SightingState.Draft,
            note = "", count = 1, behavior = "Resting", photo = Color(0xFF5C6B3E), mine = true, lowConfidence = true,
        ),
        Sighting(
            id = "m2", speciesId = "pig", title = "Philippine Warty Pig", observer = "Mike U.", initials = "MU",
            place = "Baybay, Leyte", time = "Today, 9:41 AM", state = SightingState.Waiting,
            note = "Pair rooting along the forest edge.", count = 2, behavior = "Foraging",
            photo = Color(0xFF8A6E52), mine = true,
        ),
        Sighting(
            id = "m3", speciesId = "hornbill", title = "Rufous Hornbill", observer = "Mike U.", initials = "MU",
            place = "Mt. Pangasugan", time = "Last week", state = SightingState.Verified,
            note = "Two birds calling from the canopy.", count = 2, behavior = "Calling",
            photo = Color(0xFFB5562E), mine = true, confirmations = 3,
        ),
        Sighting(
            id = "m4", speciesId = null, title = "Gecko (species?)", observer = "Mike U.", initials = "MU",
            place = "VSU dorm", time = "Last week", state = SightingState.Draft,
            note = "Photo is blurry.", count = 1, behavior = "Resting", photo = Color(0xFF7A8C5A),
            mine = true, lowConfidence = true,
        ),
    )

    val nearby = sightings.filter { it.id == "s1" || it.id == "s2" }
    val feed = listOf(sightings.first { it.id == "f1" }, sightings.first { it.id == "f2" }, sightings.first { it.id == "s2" })
    val myLog = sightings.filter { it.mine }

    val league = listOf(
        LeagueRow(1, "JL", "Julie L.", "Mt. Pangasugan", 310),
        LeagueRow(2, "BC", "Bevis C.", "VSU campus", 285),
        LeagueRow(3, "KC", "Kurth C.", "Baybay", 240),
        LeagueRow(4, "MU", "Mike U. (you)", "Baybay", 215, me = true),
        LeagueRow(5, "JF", "Jack F.", "Ormoc", 190),
        LeagueRow(6, "RA", "Rosa A.", "Tacloban", 160),
        LeagueRow(7, "DM", "Dan M.", "Palo", 120),
    )

    fun speciesById(id: String?): Species? = species.firstOrNull { it.id == id }
    fun sightingById(id: String): Sighting = sightings.firstOrNull { it.id == id } ?: sightings[0]
}
