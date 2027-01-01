package dk.arnested.shelters

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dk.arnested.shelters.core.AndroidLocationSource
import kotlinx.coroutines.launch

/** The app on a phone. In Android Auto, the car module draws the screens. */
class MainActivity : ComponentActivity() {
    private val model: PhoneModel by viewModels { viewModelFactory { initializer { PhoneModel.create(applicationContext) } } }

    private val permissionRequest =
        registerForActivityResult(RequestMultiplePermissions()) {
            model.state.checkLocationPermission()
            val canAskAgain = AndroidLocationSource.PERMISSIONS.any(::shouldShowRequestPermissionRationale)
            // After two refusals, Android does not show the dialog again.
            if (!model.state.locationAllowed.value && !canAskAgain) {
                Toast.makeText(this, R.string.permission_denied, Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SheltersTheme {
                PhoneScreen(
                    model = model,
                    onAllowLocation = { permissionRequest.launch(AndroidLocationSource.PERMISSIONS.toTypedArray()) },
                )
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.refreshShelters()
                model.state.checkLocationPermission()
                model.state.trackPosition()
            }
        }
    }
}
