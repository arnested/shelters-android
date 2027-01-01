package dk.arnested.shelters.core

import android.app.Application
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.test.core.app.ApplicationProvider
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertSame

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ShelterRepositoryTest {
    class CarService : Service() {
        override fun onBind(intent: Intent): IBinder? = null
    }

    @Test
    fun `the phone and the car share the data`() {
        val phone = ApplicationProvider.getApplicationContext<Application>()
        val car = Robolectric.buildService(CarService::class.java).get()

        assertSame(ShelterRepository.shared(phone), ShelterRepository.shared(car))
    }
}
