package dk.arnested.shelters.car

import android.content.pm.PackageManager.FEATURE_AUTOMOTIVE
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.util.Log
import androidx.car.app.CarContext
import androidx.car.app.hardware.CarHardwareManager
import androidx.car.app.hardware.common.CarValue
import androidx.car.app.hardware.common.OnCarDataAvailableListener
import androidx.car.app.hardware.info.EnergyLevel
import androidx.core.content.ContextCompat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** How far the car can drive on the energy that is left in the battery or the tank. */
interface RangeSource {
    val permission: String
    val isAllowed: Boolean

    /** The range in meters, or null if the car does not tell it. Collect it only when [isAllowed] is true. */
    fun ranges(): Flow<Double?>
}

class CarRangeSource(
    private val carContext: CarContext,
) : RangeSource {
    override val permission =
        if (carContext.packageManager.hasSystemFeature(FEATURE_AUTOMOTIVE)) CAR_ENERGY else CAR_FUEL

    override val isAllowed: Boolean
        get() = carContext.checkSelfPermission(permission) == PERMISSION_GRANTED

    override fun ranges(): Flow<Double?> =
        callbackFlow {
            val listener = OnCarDataAvailableListener<EnergyLevel> { trySend(rangeOf(it)) }
            val info =
                try {
                    carContext.getCarService(CarHardwareManager::class.java).carInfo.also {
                        it.addEnergyLevelListener(ContextCompat.getMainExecutor(carContext), listener)
                    }
                } catch (e: RuntimeException) {
                    // The range is an extra. The app works without it.
                    Log.w("Shelters", "The car does not tell its range", e)
                    null
                }
            awaitClose { info?.removeEnergyLevelListener(listener) }
        }

    private companion object {
        /** Android Automotive OS and Android Auto have different permissions for the same thing. */
        const val CAR_ENERGY = "android.car.permission.CAR_ENERGY"
        const val CAR_FUEL = "com.google.android.gms.permission.CAR_FUEL"
    }
}

/** Some cars send zero when they do not know the range. */
internal fun rangeOf(level: EnergyLevel): Double? =
    level.rangeRemainingMeters
        .takeIf { it.status == CarValue.STATUS_SUCCESS }
        ?.value
        ?.toDouble()
        ?.takeIf { it.isFinite() && it > 0 }

/** The range that all screens in the car share. */
class RangeState(
    private val source: RangeSource,
) {
    private val mutableAllowed = MutableStateFlow(source.isAllowed)
    private val mutableMeters = MutableStateFlow<Double?>(null)

    val permission: String = source.permission
    val allowed: StateFlow<Boolean> = mutableAllowed.asStateFlow()
    val meters: StateFlow<Double?> = mutableMeters.asStateFlow()

    /** Call this after the user answers a permission request, and when the app comes back. */
    fun checkPermission() {
        mutableAllowed.value = source.isAllowed
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun track() {
        allowed
            .flatMapLatest { if (it) source.ranges() else flowOf(null) }
            .collect { mutableMeters.value = it }
    }
}
