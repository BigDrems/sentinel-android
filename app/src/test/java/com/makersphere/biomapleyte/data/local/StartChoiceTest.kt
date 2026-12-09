package com.makersphere.biomapleyte.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

/** "Get started" is remembered on this install only (LT8 step 16, fix 1). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36])
class StartChoiceTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun aFreshInstall_hasNotChosen() = assertFalse(StartChoice(context).localStartChosen)

    @Test
    fun theChoice_isKeptForTheNextLaunch() {
        StartChoice(context).chooseLocalStart()
        assertTrue(StartChoice(context).localStartChosen) // a new instance reads it back from the phone
    }

    @Test
    fun clearingTheAppsData_forgetsIt() {
        StartChoice(context).chooseLocalStart()
        context.getSharedPreferences(StartChoice.FILE, Context.MODE_PRIVATE).edit().clear().commit()
        assertFalse(StartChoice(context).localStartChosen)
    }

    @Test
    fun theFile_isExcludedFromBackupAndDeviceTransfer() {
        val rules = listOf("data_extraction_rules", "backup_rules").map { name ->
            val id = context.resources.getIdentifier(name, "xml", context.packageName)
            context.resources.getXml(id).use { parser ->
                buildList {
                    while (parser.next() != XmlPullParser.END_DOCUMENT) {
                        if (parser.eventType == XmlPullParser.START_TAG && parser.name == "exclude") {
                            add(parser.getAttributeValue(null, "domain") + ":" + parser.getAttributeValue(null, "path"))
                        }
                    }
                }
            }
        }
        // data_extraction_rules: cloud backup and device transfer; backup_rules: Android 11 and older
        assertEquals(2, rules[0].count { it == "sharedpref:${StartChoice.FILE}.xml" })
        assertTrue(rules[1].contains("sharedpref:${StartChoice.FILE}.xml"))
    }
}
