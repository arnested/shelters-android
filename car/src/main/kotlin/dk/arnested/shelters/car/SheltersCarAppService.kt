package dk.arnested.shelters.car

import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import dk.arnested.shelters.core.AndroidLocationSource
import dk.arnested.shelters.core.ShelterRepository

/** The car connects to this service and draws the screens that it returns. */
class SheltersCarAppService : CarAppService() {
    // Google's guide uses this list of trusted hosts, but the library marks it as private.
    @SuppressLint("PrivateResource")
    override fun createHostValidator(): HostValidator =
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator
                .Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }

    override fun onCreateSession(sessionInfo: SessionInfo): Session =
        SheltersSession(ShelterRepository.shared(this), ::AndroidLocationSource, ::CarRangeSource)
}
