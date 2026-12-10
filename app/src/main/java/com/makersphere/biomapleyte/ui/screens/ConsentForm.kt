package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.data.remote.AttributionPreference

/**
 * What the user has filled in on the Consent screen. [attribution] is null until they choose:
 * on the first Consent nothing is preselected (owner decision, A1).
 */
data class ConsentForm(
    val displayName: String = "",
    val attribution: AttributionPreference? = null,
    val acceptNotice: Boolean = false,
    val acceptLicense: Boolean = false,
) {
    override fun toString() = "ConsentForm(attribution=$attribution, acceptNotice=$acceptNotice, acceptLicense=$acceptLicense)"
}

/** Why a display name can't be sent. */
enum class DisplayNameProblem { Empty, TooLong, ControlCharacters }

/**
 * The display-name rules, mirroring sentinel-api `profile.parse_display_name` so the server
 * never has to refuse what this screen allowed:
 * - surrounding spaces are removed first;
 * - 1 to 40 characters, counted as Unicode code points like Python's `len` (an emoji is one,
 *   although Kotlin's `String.length` counts it as two);
 * - no control characters, line separators or paragraph separators (Cc, Zl, Zp).
 */
object ConsentRules {
    const val DISPLAY_NAME_MAX = 40

    fun normalize(raw: String): String = raw.trim()

    /** The length the server will count. */
    fun length(raw: String): Int = normalize(raw).let { it.codePointCount(0, it.length) }

    fun nameProblem(raw: String): DisplayNameProblem? {
        val name = normalize(raw)
        val length = name.codePointCount(0, name.length)
        return when {
            length == 0 -> DisplayNameProblem.Empty
            length > DISPLAY_NAME_MAX -> DisplayNameProblem.TooLong
            name.codePoints().anyMatch { Character.getType(it) in REFUSED_TYPES } -> DisplayNameProblem.ControlCharacters
            else -> null
        }
    }

    /** "Agree and continue" works only with a valid name, a chosen attribution and both boxes ticked. */
    fun canSubmit(form: ConsentForm): Boolean =
        nameProblem(form.displayName) == null && form.attribution != null && form.acceptNotice && form.acceptLicense

    private val REFUSED_TYPES = setOf(
        Character.CONTROL.toInt(),
        Character.LINE_SEPARATOR.toInt(),
        Character.PARAGRAPH_SEPARATOR.toInt(),
    )
}
