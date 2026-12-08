package com.makersphere.biomapleyte.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "LocationReader"
private const val TIMEOUT_MS = 15_000L
private const val APPROXIMATE_MAX_AGE_MS = 10 * 60_000L

/** One reading of where the phone was, and when. */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?, // null if the phone didn't report it
    val timestampMillis: Long, // when the fix was made, not when the photo was taken
) {
    // Exact places of rare animals are sensitive, so never print them, even by accident in a log.
    override fun toString() = "LocationFix(hidden)"
}

fun hasFineLocation(context: Context): Boolean = isGranted(context, Manifest.permission.ACCESS_FINE_LOCATION)

/** True for precise or approximate location. */
fun hasAnyLocation(context: Context): Boolean =
    hasFineLocation(context) || isGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION)

/** False when Location is switched off for the whole phone (quick settings or Settings → Location). */
fun isLocationOn(context: Context): Boolean {
    val manager = context.getSystemService(LocationManager::class.java) ?: return false
    return LocationManagerCompat.isLocationEnabled(manager)
}

private fun isGranted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** Reads the phone's location once, only when asked. It never keeps tracking. */
class LocationReader(private val context: Context) {

    private val client = LocationServices.getFusedLocationProviderClient(context)

    /** Returns one fix, or null if there is no permission, it fails, or it takes over 15 seconds. */
    suspend fun readOnce(): LocationFix? {
        if (!hasAnyLocation(context)) return null
        return withTimeoutOrNull(TIMEOUT_MS) { requestLocation() }?.toFix()
    }

    // Turns Google's callback style into a function that waits for the answer.
    @SuppressLint("MissingPermission") // readOnce() checks it first
    private suspend fun requestLocation(): Location? = suspendCancellableCoroutine { waiting ->
        val request = CurrentLocationRequest.Builder()
            .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
            // Precise: always measure again. Approximate: Android refreshes it rarely, so a
            // recent one is fine (it is only accurate to a kilometer or more anyway).
            .setMaxUpdateAgeMillis(if (hasFineLocation(context)) 0L else APPROXIMATE_MAX_AGE_MS)
            .build()

        // On timeout, or when the screen closes, this tells Google Play services to stop.
        val cancellation = CancellationTokenSource()
        waiting.invokeOnCancellation { cancellation.cancel() }

        client.getCurrentLocation(request, cancellation.token).addOnCompleteListener { task ->
            if (!task.isSuccessful && !task.isCanceled) Log.w(TAG, "Could not read the location", task.exception)
            if (waiting.isActive) waiting.resume(if (task.isSuccessful) task.result else null)
        }
    }
}

private fun Location.toFix() = LocationFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = if (hasAccuracy()) accuracy else null,
    timestampMillis = time,
)
