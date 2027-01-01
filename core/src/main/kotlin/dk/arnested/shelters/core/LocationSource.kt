package dk.arnested.shelters.core

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.location.LocationRequestCompat
import dk.arnested.shelters.data.Position
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

interface LocationSource {
    val isAllowed: Boolean

    /** False while location is turned off for all apps. */
    fun isTurnedOn(): Flow<Boolean>

    /** The position of the car or phone. Collect it only when [isAllowed] is true. */
    fun positions(): Flow<Position>
}

class AndroidLocationSource(
    private val context: Context,
) : LocationSource {
    private val manager = context.getSystemService(LocationManager::class.java)

    override val isAllowed: Boolean
        get() = PERMISSIONS.any { context.checkSelfPermission(it) == PERMISSION_GRANTED }

    override fun isTurnedOn(): Flow<Boolean> =
        callbackFlow {
            val receiver =
                object : BroadcastReceiver() {
                    override fun onReceive(
                        context: Context,
                        intent: Intent,
                    ) {
                        trySend(LocationManagerCompat.isLocationEnabled(manager))
                    }
                }
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(LocationManager.MODE_CHANGED_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            trySend(LocationManagerCompat.isLocationEnabled(manager))
            awaitClose { context.unregisterReceiver(receiver) }
        }

    // Lint does not see that the listener can be removed without the permission.
    @SuppressLint("MissingPermission")
    override fun positions(): Flow<Position> =
        callbackFlow {
            var hasNewPosition = false
            val listener =
                LocationListenerCompat {
                    hasNewPosition = true
                    trySend(it.toPosition())
                }
            try {
                lastKnownLocation()?.let {
                    if (it.isRecent()) {
                        trySend(it.toPosition())
                    } else {
                        // The car can be far from there now. An old position is better than nothing in a
                        // parking garage, but the first position decides which shelters the app shows.
                        launch {
                            delay(PATIENCE_MILLIS)
                            if (!hasNewPosition) trySend(it.toPosition())
                        }
                    }
                }
                provider()?.let {
                    val request =
                        LocationRequestCompat
                            .Builder(INTERVAL_MILLIS)
                            // Lower quality does not use GPS, and a car can have no other source.
                            .setQuality(LocationRequestCompat.QUALITY_HIGH_ACCURACY)
                            .setMinUpdateDistanceMeters(DISTANCE_METERS)
                            .build()
                    LocationManagerCompat.requestLocationUpdates(manager, it, request, listener, context.mainLooper)
                }
            } catch (_: SecurityException) {
                // The user took the permission back. The list stays as it is.
            }
            awaitClose { LocationManagerCompat.removeUpdates(manager, listener) }
        }

    @Throws(SecurityException::class)
    private fun lastKnownLocation(): Location? =
        manager
            .getProviders(true)
            .mapNotNull(manager::getLastKnownLocation)
            .maxByOrNull { it.elapsedRealtimeNanos }

    private fun provider(): String? {
        val available = manager.allProviders
        return listOfNotNull(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocationManager.FUSED_PROVIDER else null,
            LocationManager.GPS_PROVIDER.takeIf { context.checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED },
            LocationManager.NETWORK_PROVIDER,
        ).firstOrNull { it in available }
    }

    private fun Location.isRecent() = SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos < RECENT_NANOS

    private fun Location.toPosition() = Position(latitude, longitude)

    companion object {
        val PERMISSIONS = listOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
        private const val INTERVAL_MILLIS = 5_000L
        private const val DISTANCE_METERS = 50f
        private const val PATIENCE_MILLIS = 20_000L

        /** A car on a motorway drives about four kilometers in this time. */
        private val RECENT_NANOS = TimeUnit.MINUTES.toNanos(2)
    }
}
