package dk.arnested.shelters.car

import android.annotation.SuppressLint
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Session
import androidx.car.app.SessionInfo
import androidx.car.app.validation.HostValidator
import dk.arnested.shelters.data.ShelterStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File

/** The car connects to this service and draws the screens that it returns. */
class SheltersCarAppService : CarAppService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val repository by lazy {
        ShelterRepository(
            store = ShelterStore(File(filesDir, "shelters")) { assets.open("shelters.geojson") },
            installedAt = packageManager.getPackageInfo(packageName, 0).lastUpdateTime,
            scope = scope,
        )
    }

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

    override fun onCreateSession(sessionInfo: SessionInfo): Session = SheltersSession(repository, ::AndroidLocationSource)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
