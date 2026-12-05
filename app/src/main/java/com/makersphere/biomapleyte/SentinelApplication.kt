package com.makersphere.biomapleyte

import android.app.Application
import androidx.room.Room
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.SentinelDatabase

/**
 * Android creates this once, before any screen. It holds the objects the whole app shares.
 * "by lazy" = built the first time someone asks, then reused.
 */
class SentinelApplication : Application() {
    val draftRepository: DraftRepository by lazy {
        val database = Room.databaseBuilder(this, SentinelDatabase::class.java, "sentinel.db").build()
        DraftRepository(database.draftDao(), filesDir)
    }
}
