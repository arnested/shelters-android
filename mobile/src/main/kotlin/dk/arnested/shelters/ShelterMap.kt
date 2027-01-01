package dk.arnested.shelters

import android.content.Context
import android.graphics.RectF
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.Site
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.maps.UiSettings
import org.maplibre.android.style.expressions.Expression.coalesce
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.has
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.not
import org.maplibre.android.style.expressions.Expression.step
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.toString
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import kotlin.coroutines.resume

// OpenFreeMap is free and needs no key. To use another map service, change this address.
private const val MAP = "https://tiles.openfreemap.org/styles/liberty"

private const val LIGHT_BACKGROUND = "#F0ECE4"
private const val DARK_BACKGROUND = "#35312D"

/** The app shows the shelters on this map until the real map is ready. It needs no network connection. */
private fun emptyMap(background: String) =
    """{"version":8,"sources":{},"layers":[{"id":"empty","type":"background","paint":{"background-color":"$background"}}]}"""

private const val SITES = "sites"
private const val CLUSTERS = "clusters"
private const val COUNTS = "counts"
private const val SELECTED = "selected"
private const val ME = "me"
private const val MARKER = "shelters-marker"
private const val ID = "id"
private const val COUNT = "point_count"

private const val GREEN = "#2E5E3E"
private const val BLUE = "#1A73E8"
private const val WHITE = "#FFFFFF"

private const val CLUSTER_RADIUS = 45
private const val LAST_CLUSTER_ZOOM = 12
private const val TAP_RADIUS_DP = 16
private const val MOVE_MILLIS = 800
private const val MARGINS_SETTLE_MILLIS = 100L

/** The smallest area that the map shows, so that it does not zoom in more on one result than on a site. */
private const val LEAST_LATITUDES = 0.02
private const val LEAST_LONGITUDES = 0.035

/** Space for the whole marker at the edge of the map. */
private val MARKER_MARGIN = 20.dp

private val denmark =
    CameraPosition
        .Builder()
        .target(LatLng(56.1, 10.6))
        .zoom(5.6)
        .build()

/**
 * All sites on a map, or only the results during a search.
 * A bubble with a number replaces sites that are close to each other.
 * The panel covers the lowest part of the map.
 */
@Composable
fun ShelterMap(
    model: PhoneModel,
    covered: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val language = LocalConfiguration.current.locales[0].language
    val isDark = isSystemInDarkTheme()
    val background = if (isDark) DARK_BACKGROUND else LIGHT_BACKGROUND
    val index by model.state.index.collectAsStateWithLifecycle()
    val position by model.state.position.collectAsStateWithLifecycle()
    val pages by model.pages.collectAsStateWithLifecycle()
    val results by model.results.collectAsStateWithLifecycle()
    val allSites = index?.sites.orEmpty()
    val sites = results ?: allSites
    val sitesById = remember(allSites) { allSites.associateBy { it.shelters.first().id } }

    val view = rememberMapView(context, model.camera ?: denmark, background)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var isComplete by remember { mutableStateOf(false) }
    val onTap by rememberUpdatedState { id: String ->
        val site = sitesById[id]
        if (site != null) model.open(site)
    }

    val hasNetwork by rememberHasNetwork(context)
    LaunchedEffect(view) {
        view.getMapAsync {
            it.uiSettings.isRotateGesturesEnabled = false
            it.uiSettings.isTiltGesturesEnabled = false
            it.addOnCameraIdleListener { model.camera = it.cameraPosition }
            it.addOnMapClickListener { point ->
                it.onTap(context, point) { id -> onTap(id) }.also { isHit -> if (isHit) model.onMapMovedByHand() }
            }
            map = it
        }
    }
    LaunchedEffect(map, hasNetwork) {
        val ready = map ?: return@LaunchedEffect
        if (style == null) {
            style = ready.load(emptyMap(background)).apply { addSheltersLayers(context, hasLetters = false) }
        }
        if (isComplete) return@LaunchedEffect
        val json =
            withContext(Dispatchers.IO) {
                MapStyleStore(context.cacheDir).load(MAP)?.let { if (isDark) withDarkColors(it) else it }
            } ?: return@LaunchedEffect
        isComplete = true
        style =
            ready.load(json).apply {
                translateNames(language)
                addSheltersLayers(context, hasLetters = true)
            }
    }
    LaunchedEffect(map, covered) {
        map?.uiSettings?.placeCredits(with(density) { (covered + 4.dp).roundToPx() })
    }
    LaunchedEffect(style, sites) { style?.show(SITES, sites.map(::featureOf)) }
    LaunchedEffect(style, position) { style?.show(ME, listOfNotNull(position?.let(::featureOf))) }
    LaunchedEffect(style, pages) {
        val selected = pages.lastOrNull()?.position
        style?.show(SELECTED, listOfNotNull(selected?.let(::featureOf)))
    }
    val margins by rememberUpdatedState(marginsOf(covered))
    LaunchedEffect(map) {
        val ready = map ?: return@LaunchedEffect
        ready.addOnCameraMoveStartedListener { if (it == REASON_API_GESTURE) model.onMapMovedByHand() }
        model.targets.collect {
            model.area = null
            when (it) {
                is Target.Place -> {
                    val zoom = maxOf(it.zoom, ready.cameraPosition.zoom)
                    ready.animateCamera(CameraUpdateFactory.newLatLngZoom(it.position.toLatLng(), zoom), MOVE_MILLIS)
                }

                // The next effect moves the map.
                is Target.Area -> {
                    model.area = areaOf(it.positions)
                }

                is Target.Earlier -> {
                    ready.animateCamera(CameraUpdateFactory.newCameraPosition(it.camera), MOVE_MILLIS)
                }
            }
        }
    }
    LaunchedEffect(map, model.area, margins) {
        val bounds = model.area ?: return@LaunchedEffect
        // The margins change many times while the keyboard opens or closes.
        delay(MARGINS_SETTLE_MILLIS)
        map?.animateCamera(with(margins) { CameraUpdateFactory.newLatLngBounds(bounds, left, top, right, bottom) }, MOVE_MILLIS)
    }

    AndroidView(factory = { view }, modifier = modifier)
}

private data class Margins(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/** The parts of the map that have no room for a result. */
@Composable
private fun marginsOf(covered: Dp): Margins {
    val density = LocalDensity.current
    val insets = WindowInsets.safeDrawing
    val marker = with(density) { MARKER_MARGIN.roundToPx() }
    return Margins(
        left = marker,
        top = marker + insets.getTop(density),
        right = marker + insets.getRight(density, LocalLayoutDirection.current),
        bottom = marker + with(density) { covered.roundToPx() },
    )
}

internal fun areaOf(positions: List<Position>): LatLngBounds {
    val latitudes = positions.map { it.latitude }
    val longitudes = positions.map { it.longitude }
    val extraLatitudes = (LEAST_LATITUDES - (latitudes.max() - latitudes.min())).coerceAtLeast(0.0) / 2
    val extraLongitudes = (LEAST_LONGITUDES - (longitudes.max() - longitudes.min())).coerceAtLeast(0.0) / 2
    return LatLngBounds.from(
        latitudes.max() + extraLatitudes,
        longitudes.max() + extraLongitudes,
        latitudes.min() - extraLatitudes,
        longitudes.min() - extraLongitudes,
    )
}

@Composable
private fun rememberMapView(
    context: Context,
    camera: CameraPosition,
    background: String,
): MapView {
    val view =
        remember {
            MapLibre.getInstance(context)
            val options =
                MapLibreMapOptions
                    .createFromAttributes(context)
                    .camera(camera)
                    .foregroundLoadColor(background.toColorInt())
            MapView(context, options).apply { onCreate(null) }
        }
    DisposableEffect(view) { onDispose { view.onDestroy() } }
    LifecycleStartEffect(view) {
        view.onStart()
        onStopOrDispose { view.onStop() }
    }
    LifecycleResumeEffect(view) {
        view.onResume()
        onPauseOrDispose { view.onPause() }
    }
    return view
}

/** The app tries to get the map again when this changes. */
@Composable
private fun rememberHasNetwork(context: Context): State<Boolean> {
    val hasNetwork = remember { mutableStateOf(false) }
    DisposableEffect(context) {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    hasNetwork.value = true
                }

                override fun onLost(network: Network) {
                    hasNetwork.value = false
                }
            }
        manager.registerDefaultNetworkCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { manager.unregisterNetworkCallback(callback) }
    }
    return hasNetwork
}

private suspend fun MapLibreMap.load(json: String): Style =
    suspendCancellableCoroutine { result ->
        setStyle(Style.Builder().fromJson(json)) { if (result.isActive) result.resume(it) }
    }

private fun UiSettings.placeCredits(bottom: Int) {
    setLogoMargins(logoMarginLeft, logoMarginTop, logoMarginRight, bottom)
    setAttributionMargins(attributionMarginLeft, attributionMarginTop, attributionMarginRight, bottom)
}

/** The map service shows names in English if it has them. */
private fun Style.translateNames(language: String) {
    val name = coalesce(get("name:$language"), get("name"))
    for (layer in layers.filterIsInstance<SymbolLayer>()) {
        val current = layer.textField
        if (current.isExpression && "name_en" in current.expression.toString()) layer.setProperties(textField(name))
    }
}

private fun Style.addSheltersLayers(
    context: Context,
    hasLetters: Boolean,
) {
    ResourcesCompat.getDrawable(context.resources, R.drawable.ic_marker, null)?.let { addImage(MARKER, it) }
    val clustering =
        GeoJsonOptions()
            .withCluster(true)
            .withClusterRadius(CLUSTER_RADIUS)
            .withClusterMaxZoom(LAST_CLUSTER_ZOOM)
    addSource(GeoJsonSource(SITES, FeatureCollection.fromFeatures(emptyList()), clustering))
    addSource(GeoJsonSource(SELECTED))
    addSource(GeoJsonSource(ME))

    addLayer(
        CircleLayer(CLUSTERS, SITES).withFilter(has(COUNT)).withProperties(
            circleColor(GREEN),
            circleRadius(step(get(COUNT), literal(15), stop(10, 18), stop(100, 23))),
            circleStrokeColor(WHITE),
            circleStrokeWidth(2f),
        ),
    )
    if (hasLetters) {
        addLayer(
            SymbolLayer(COUNTS, SITES).withFilter(has(COUNT)).withProperties(
                textField(toString(get(COUNT))),
                textFont(arrayOf("Noto Sans Regular")),
                textSize(13f),
                textColor(WHITE),
                textAllowOverlap(true),
                textIgnorePlacement(true),
            ),
        )
    }
    addLayer(markers(SITES, size = 1f).withFilter(not(has(COUNT))))
    addLayer(
        CircleLayer(ME, ME).withProperties(
            circleColor(BLUE),
            circleRadius(8f),
            circleStrokeColor(WHITE),
            circleStrokeWidth(3f),
        ),
    )
    addLayer(markers(SELECTED, size = 1.6f))
}

private fun markers(
    source: String,
    size: Float,
) = SymbolLayer(source, source).withProperties(
    iconImage(MARKER),
    iconSize(size),
    iconAllowOverlap(true),
    iconIgnorePlacement(true),
)

private fun Style.show(
    source: String,
    features: List<Feature>,
) {
    getSourceAs<GeoJsonSource>(source)?.setGeoJson(FeatureCollection.fromFeatures(features))
}

/** Opens the site at the point, or zooms in on the bubble there. */
private fun MapLibreMap.onTap(
    context: Context,
    point: LatLng,
    onSite: (String) -> Unit,
): Boolean {
    val center = projection.toScreenLocation(point)
    val radius = TAP_RADIUS_DP * context.resources.displayMetrics.density
    val area = RectF(center.x - radius, center.y - radius, center.x + radius, center.y + radius)
    val feature =
        queryRenderedFeatures(area, SITES, CLUSTERS).minByOrNull {
            val place = projection.toScreenLocation(it.latLng())
            (place.x - center.x) * (place.x - center.x) + (place.y - center.y) * (place.y - center.y)
        } ?: return false
    if (feature.hasProperty(ID)) {
        onSite(feature.getStringProperty(ID))
    } else {
        val zoom = style?.getSourceAs<GeoJsonSource>(SITES)?.getClusterExpansionZoom(feature) ?: return false
        animateCamera(CameraUpdateFactory.newLatLngZoom(feature.latLng(), zoom + 0.5), MOVE_MILLIS)
    }
    return true
}

private fun featureOf(site: Site): Feature = featureOf(site.position).apply { addStringProperty(ID, site.shelters.first().id) }

private fun featureOf(position: Position): Feature = Feature.fromGeometry(Point.fromLngLat(position.longitude, position.latitude))

private fun Feature.latLng(): LatLng = (geometry() as Point).let { LatLng(it.latitude(), it.longitude()) }

private fun Position.toLatLng() = LatLng(latitude, longitude)
