package dk.arnested.shelters

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dk.arnested.shelters.core.R as CoreR

private val PEEK_HEIGHT = 300.dp
private val HANDLE_HEIGHT = 48.dp
private val SHEET_CORNER = 28.dp
private val SIDE_PANEL_WIDTH = 380.dp

/** The search field and about two results, above the keyboard. */
private val SEARCH_HEIGHT = 280.dp

/** The part of the map that the user sees during a search, also on a small phone with a large keyboard. */
private val LEAST_MAP_HEIGHT = 120.dp

/** A map and a panel. The panel is at the side if the screen is wider than it is high. */
@Composable
fun PhoneScreen(
    model: PhoneModel,
    onAllowLocation: () -> Unit,
    map: @Composable (Dp, Modifier) -> Unit = { covered, modifier -> ShelterMap(model, covered, modifier) },
) {
    val query by model.query.collectAsStateWithLifecycle()
    val pages by model.pages.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val keyboard = WindowInsets.ime
    val askForLocation = {
        model.expectPosition()
        onAllowLocation()
    }
    BackHandler(enabled = pages.isNotEmpty() || query.isNotEmpty()) {
        // This runs before the keyboard can close itself.
        if (keyboard.getBottom(density) > 0) focus.clearFocus() else model.goBack()
    }

    BoxWithConstraints {
        if (maxWidth > maxHeight) {
            Row {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxHeight(),
                ) {
                    Panel(
                        model = model,
                        onAllowLocation = askForLocation,
                        modifier =
                            Modifier
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Top))
                                .width(SIDE_PANEL_WIDTH),
                    )
                }
                val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                MapArea(model, askForLocation, Modifier.weight(1f), map, covered = bottom)
            }
        } else {
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            SheetLayout(
                model = model,
                page = pages.lastOrNull(),
                onAllowLocation = askForLocation,
                height = maxHeight,
                top = top,
                map = map,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SheetLayout(
    model: PhoneModel,
    page: Page?,
    onAllowLocation: () -> Unit,
    height: Dp,
    top: Dp,
    map: @Composable (Dp, Modifier) -> Unit,
) {
    val query by model.query.collectAsStateWithLifecycle()
    val keyboard = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    val isSearching = page == null && (query.isNotBlank() || keyboard > 0.dp)
    val peekHeight = PEEK_HEIGHT + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val searchHeight =
        maxOf(if (query.isBlank()) peekHeight else height / 2, keyboard + SEARCH_HEIGHT)
            .coerceAtMost(height - top - LEAST_MAP_HEIGHT)
    val visibleHeight = if (isSearching) searchHeight else peekHeight

    val scaffold = rememberBottomSheetScaffoldState()
    val focus = LocalFocusManager.current
    LaunchedEffect(page) {
        if (page != null) focus.clearFocus()
        // The user sees the place on the map and the most important facts at the same time.
        if (page?.position != null) scaffold.bottomSheetState.partialExpand()
    }
    LaunchedEffect(isSearching) {
        // If the panel already has the right state, a move ends at the old height.
        if (scaffold.bottomSheetState.currentValue == SheetValue.Expanded) scaffold.bottomSheetState.partialExpand()
    }
    BottomSheetScaffold(
        scaffoldState = scaffold,
        sheetPeekHeight = visibleHeight,
        sheetContent = {
            Panel(
                model = model,
                onAllowLocation = onAllowLocation,
                // During a search, the user cannot pull the panel over the map.
                modifier = Modifier.height((if (isSearching) searchHeight else height - top) - HANDLE_HEIGHT),
            )
        },
    ) {
        // The map keeps its size during a search, because it is slow to change it while the keyboard moves.
        MapArea(
            model,
            onAllowLocation,
            Modifier.padding(bottom = peekHeight - SHEET_CORNER),
            map,
            // The round corners of the panel cover only the lowest part of the map.
            covered = visibleHeight - peekHeight + SHEET_CORNER,
        )
    }
}

@Composable
private fun MapArea(
    model: PhoneModel,
    onAllowLocation: () -> Unit,
    modifier: Modifier,
    map: @Composable (Dp, Modifier) -> Unit,
    covered: Dp,
) {
    val context = LocalContext.current
    Box(modifier.fillMaxSize()) {
        map(covered, Modifier.fillMaxSize())
        SmallFloatingActionButton(
            onClick = { model.onMyPosition(context, onAllowLocation) },
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                    .padding(end = 16.dp, bottom = covered + 16.dp),
        ) {
            Icon(painterResource(CoreR.drawable.ic_location), stringResource(R.string.my_location))
        }
    }
}

private fun PhoneModel.onMyPosition(
    context: Context,
    onAllowLocation: () -> Unit,
) {
    expectPosition()
    when {
        !state.locationAllowed.value -> onAllowLocation()
        !state.locationTurnedOn.value -> Toast.makeText(context, R.string.nearby_turned_off, Toast.LENGTH_LONG).show()
        else -> showMyPosition()
    }
}
