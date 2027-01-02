package dk.arnested.shelters

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dk.arnested.shelters.core.SEPARATOR
import dk.arnested.shelters.core.Section
import dk.arnested.shelters.core.facilityFacts
import dk.arnested.shelters.core.licenses
import dk.arnested.shelters.core.nameOf
import dk.arnested.shelters.core.privacyPolicy
import dk.arnested.shelters.core.stayFacts
import dk.arnested.shelters.core.textOf
import dk.arnested.shelters.data.NearbySite
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.Shelter
import dk.arnested.shelters.data.Site
import dk.arnested.shelters.car.R as CarR
import dk.arnested.shelters.core.R as CoreR

/** The list with the search field, or the page that the user opened. */
@Composable
fun Panel(
    model: PhoneModel,
    onAllowLocation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages by model.pages.collectAsStateWithLifecycle()
    val position by model.state.position.collectAsStateWithLifecycle()
    val scrolling = rememberSaveableStateHolder()
    var open by remember { mutableStateOf(pages) }
    LaunchedEffect(pages) {
        // The list and the pages below this one keep their scroll position. A closed page starts at the top again.
        for (closed in open - pages.toSet()) scrolling.removeState(keyOf(closed))
        open = pages
    }
    Column(modifier) {
        val page = pages.lastOrNull()
        scrolling.SaveableStateProvider(keyOf(page)) {
            when (page) {
                null -> SiteList(model, onAllowLocation)
                is Page.OfSite -> SitePage(page.site, model)
                is Page.OfShelter -> ShelterPage(page.shelter, position, model)
                Page.About -> AboutPage(model)
                Page.Licenses -> LongTextPage(CoreR.string.licenses, model) { licenses() }
                Page.Privacy -> LongTextPage(CoreR.string.privacy, model) { privacyPolicy() }
            }
        }
    }
}

private fun keyOf(page: Page?): String =
    when (page) {
        null -> "list"
        is Page.OfSite -> "site ${page.site.shelters.first().id}"
        is Page.OfShelter -> "shelter ${page.shelter.id}"
        Page.About -> "about"
        Page.Licenses -> "licenses"
        Page.Privacy -> "privacy"
    }

@Composable
private fun SiteList(
    model: PhoneModel,
    onAllowLocation: () -> Unit,
) {
    val query by model.query.collectAsStateWithLifecycle()
    val sites by model.sites.collectAsStateWithLifecycle()
    Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SearchField(query, model::search, Modifier.weight(1f))
        IconButton(onClick = model::openAbout) {
            Icon(painterResource(CoreR.drawable.ic_info), stringResource(CoreR.string.about))
        }
    }
    // The results of a new search start at the top.
    val scroll = rememberSaveable(query, saver = LazyListState.Saver) { LazyListState() }
    val rows = sites
    if (rows.isNullOrEmpty()) {
        NoSites(model, isLoading = rows == null, onAllowLocation)
        return
    }
    LazyColumn(state = scroll, contentPadding = bottomPadding()) {
        if (query.isBlank()) {
            item { Heading(stringResource(CoreR.string.nearby_title)) }
        }
        items(rows) { SiteRow(it) { model.open(it.site) } }
    }
}

@Composable
private fun SearchField(
    query: String,
    onChange: (String) -> Unit,
    modifier: Modifier,
) {
    val focus = LocalFocusManager.current
    TextField(
        value = query,
        onValueChange = onChange,
        modifier = modifier,
        placeholder = { Text(stringResource(CoreR.string.search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(painterResource(CoreR.drawable.ic_search), null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onChange("") }) {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear))
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        shape = MaterialTheme.shapes.extraLarge,
        colors =
            TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
    )
}

/** Explains why the list is empty. */
@Composable
private fun NoSites(
    model: PhoneModel,
    isLoading: Boolean,
    onAllowLocation: () -> Unit,
) {
    val query by model.query.collectAsStateWithLifecycle()
    val allowed by model.state.locationAllowed.collectAsStateWithLifecycle()
    val turnedOn by model.state.locationTurnedOn.collectAsStateWithLifecycle()
    val needsPermission = !isLoading && query.isBlank() && !allowed
    val message =
        when {
            isLoading -> stringResource(CoreR.string.nearby_loading)
            query.isNotBlank() -> stringResource(CoreR.string.search_nothing)
            needsPermission -> stringResource(CarR.string.nearby_not_allowed)
            !turnedOn -> stringResource(R.string.nearby_turned_off)
            else -> stringResource(CoreR.string.nearby_loading)
        }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(message)
        if (needsPermission) {
            Button(onClick = onAllowLocation) { Text(stringResource(CoreR.string.permission_allow)) }
        }
    }
}

@Composable
private fun SiteRow(
    nearby: NearbySite,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val site = nearby.site
    PlaceRow(
        name = context.nameOf(site),
        place = placeText(nearby.distance, site.municipality),
        facts =
            site.shelters.singleOrNull()?.let(context::stayFacts)
                ?: pluralStringResource(CoreR.plurals.shelters, site.shelters.size, site.shelters.size),
        onClick = onClick,
    )
}

@Composable
private fun PlaceRow(
    name: String,
    place: String,
    facts: String,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Detail(place)
            Detail(facts)
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun SitePage(
    site: Site,
    model: PhoneModel,
) {
    val context = LocalContext.current
    SelectionContainer { PageTitle(context.nameOf(site), model::goBack) }
    LazyColumn(contentPadding = bottomPadding()) {
        items(site.shelters) { shelter ->
            PlaceRow(
                name = context.nameOf(shelter),
                place = "",
                facts = context.stayFacts(shelter),
                onClick = { model.open(shelter) },
            )
        }
    }
}

@Composable
private fun ShelterPage(
    shelter: Shelter,
    position: Position?,
    model: PhoneModel,
) {
    val context = LocalContext.current
    // One container, so that only one text is selected at a time.
    SelectionContainer {
        Column {
            PageTitle(context.nameOf(shelter), model::goBack)
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(bottomPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Detail(placeText(position?.distanceTo(shelter.position), shelter.municipality))
                    Detail(shelter.address.orEmpty())
                    Fact(context.stayFacts(shelter))
                    Fact(context.facilityFacts(shelter))
                }
                DisableSelection {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { context.navigateTo(shelter) }) {
                            Icon(painterResource(CoreR.drawable.ic_navigate), null, Modifier.padding(end = 8.dp).size(18.dp))
                            Text(stringResource(CoreR.string.navigate))
                        }
                        webAddressOf(shelter.link)?.let { address ->
                            OutlinedButton(
                                onClick = { context.open(Intent(Intent.ACTION_VIEW, address.toUri()), R.string.website_error) },
                            ) {
                                Text(stringResource(R.string.website))
                            }
                        }
                        phoneNumberOf(shelter.link)?.let { number ->
                            OutlinedButton(
                                onClick = { context.open(Intent(Intent.ACTION_DIAL, "tel:$number".toUri()), R.string.call_error) },
                            ) {
                                Text(stringResource(R.string.call))
                            }
                        }
                        emailAddressOf(shelter.link)?.let { address ->
                            OutlinedButton(
                                onClick = { context.open(Intent(Intent.ACTION_SENDTO, "mailto:$address".toUri()), R.string.email_error) },
                            ) {
                                Text(stringResource(R.string.email))
                            }
                        }
                    }
                }
                linkTextOf(shelter.link)?.let { Text(it) }
                context.textOf(shelter)?.let { Text(it) }
            }
        }
    }
}

/** The license of the app, the data and the map, each in its own section. The licenses require the credit. */
@Composable
private fun AboutPage(model: PhoneModel) {
    val context = LocalContext.current
    val index by model.state.index.collectAsStateWithLifecycle()
    val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
    PageTitle(stringResource(CoreR.string.about), model::goBack)
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(bottomPadding()),
    ) {
        AboutSection(
            stringResource(CoreR.string.about_app),
            version?.let { stringResource(CoreR.string.about_version, it) },
            stringResource(R.string.about_app_text),
        )
        AboutSection(
            stringResource(CoreR.string.about_data),
            index?.changedOn?.let { stringResource(CoreR.string.about_changed, it) },
            stringResource(R.string.about_data_text),
        )
        AboutSection(stringResource(R.string.about_map), null, stringResource(R.string.about_map_text))
        AboutSection(stringResource(R.string.about_libraries), null, stringResource(R.string.about_libraries_text))
        OutlinedButton(onClick = model::openPrivacy, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text(stringResource(CoreR.string.privacy))
        }
        OutlinedButton(onClick = model::openLicenses, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            Text(stringResource(CoreR.string.licenses))
        }
    }
}

/** The licenses and the privacy policy must be in the app. */
@Composable
private fun LongTextPage(
    @StringRes title: Int,
    model: PhoneModel,
    read: Context.() -> List<Section>,
) {
    val context = LocalContext.current
    val sections = remember(title) { context.read() }
    val link = linkStyles()
    PageTitle(stringResource(title), model::goBack)
    LazyColumn(contentPadding = bottomPadding()) {
        for (section in sections) {
            item { Heading(section.title) }
            items(section.paragraphs) {
                Text(
                    withLinks(it, link),
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun AboutSection(
    title: String,
    fact: String?,
    html: String,
) {
    val link = linkStyles()
    Heading(title)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(AnnotatedString.fromHtml(html, link))
        fact?.let { Text(it) }
    }
}

@Composable
private fun linkStyles() = TextLinkStyles(SpanStyle(MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))

@Composable
private fun PageTitle(
    title: String,
    onBack: () -> Unit,
) {
    Row(Modifier.padding(start = 4.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
        }
        Text(
            title,
            Modifier.padding(start = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
private fun Fact(text: String) {
    if (text.isNotEmpty()) Text(text)
}

@Composable
private fun Detail(text: String) {
    if (text.isNotEmpty()) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun placeText(
    distance: Double?,
    municipality: String?,
): String {
    val context = LocalContext.current
    return listOfNotNull(distance?.let(context::distanceText), municipality).joinToString(SEPARATOR)
}

/** Space for the keyboard and for the buttons of the phone. */
@Composable
private fun bottomPadding(): PaddingValues = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()

private fun Context.navigateTo(shelter: Shelter) {
    val place = "${shelter.position.latitude},${shelter.position.longitude}"
    val uri = "geo:$place?q=$place(${Uri.encode(nameOf(shelter))})".toUri()
    open(Intent(Intent.ACTION_VIEW, uri), R.string.navigate_error)
}

private fun Context.open(
    intent: Intent,
    @StringRes error: Int,
) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, error, Toast.LENGTH_LONG).show()
    }
}
