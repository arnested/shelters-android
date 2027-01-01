package dk.arnested.shelters.core

import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import dk.arnested.shelters.data.Position
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocationSourceTest {
    private val silkeborg = Position(56.1697, 9.5451)
    private val copenhagen = Position(55.6761, 12.5683)

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val manager = shadowOf(app.getSystemService(LocationManager::class.java))
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val positions = mutableListOf<Position>()

    @BeforeTest
    fun allowLocation() {
        shadowOf(app).grantPermissions(*AndroidLocationSource.PERMISSIONS.toTypedArray())
        manager.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        manager.setProviderEnabled(LocationManager.FUSED_PROVIDER, true)
    }

    @AfterTest
    fun stop() = scope.cancel()

    private fun pass(time: Duration) = shadowOf(Looper.getMainLooper()).idleFor(time)

    private fun locationAt(position: Position) =
        Location(LocationManager.FUSED_PROVIDER).apply {
            latitude = position.latitude
            longitude = position.longitude
            accuracy = 10f
            time = System.currentTimeMillis()
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        }

    private fun startAfter(time: Duration) {
        manager.simulateLocation(LocationManager.GPS_PROVIDER, locationAt(silkeborg))
        pass(time)
        scope.launch { AndroidLocationSource(app).positions().collect(positions::add) }
        pass(Duration.ZERO)
    }

    @Test
    fun `uses a recent position at once`() {
        startAfter(Duration.ofMinutes(1))

        assertEquals(listOf(silkeborg), positions)
    }

    @Test
    fun `waits for a new position when the last one is old`() {
        startAfter(Duration.ofHours(1))
        assertEquals(emptyList(), positions)

        manager.simulateLocation(LocationManager.FUSED_PROVIDER, locationAt(copenhagen))
        pass(Duration.ofMinutes(1))

        assertEquals(listOf(copenhagen), positions)
    }

    @Test
    fun `uses an old position when no new one comes`() {
        startAfter(Duration.ofHours(1))
        pass(Duration.ofMinutes(1))

        assertEquals(listOf(silkeborg), positions)
    }
}
