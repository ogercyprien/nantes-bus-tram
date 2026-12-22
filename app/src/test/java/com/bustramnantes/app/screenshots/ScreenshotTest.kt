package com.bustramnantes.app.screenshots

import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.common.components.AppCard
import com.bustramnantes.app.presentation.common.components.BadgeSpec
import com.bustramnantes.app.presentation.common.components.BottomNavigationBar
import com.bustramnantes.app.presentation.common.navigation.Screen
import com.bustramnantes.app.presentation.common.components.ChoiceChip
import com.bustramnantes.app.presentation.common.components.DirectionDepartureRow
import com.bustramnantes.app.presentation.common.components.IconDiscRow
import com.bustramnantes.app.presentation.common.components.LineBadgeStrip
import com.bustramnantes.app.presentation.common.components.NextDepartureSize
import com.bustramnantes.app.presentation.common.components.SectionHeader
import com.bustramnantes.app.presentation.common.components.TimePill
import com.bustramnantes.app.presentation.common.components.ToggleChip
import com.bustramnantes.app.presentation.common.theme.BusEtTramTheme
import com.bustramnantes.app.presentation.disruptions.DisruptionsContent
import com.bustramnantes.app.presentation.home.EditModeList
import com.bustramnantes.app.presentation.stop.StopDetailSheetInner
import com.bustramnantes.app.presentation.itinerary.ItineraryEndpointsUiState
import com.bustramnantes.app.presentation.itinerary.ItinerarySort
import com.bustramnantes.app.presentation.itinerary.JourneyDetailHeader
import com.bustramnantes.app.presentation.itinerary.JourneySummaryCard
import com.bustramnantes.app.presentation.itinerary.FareRow
import com.bustramnantes.app.presentation.itinerary.FareSheetContent
import com.bustramnantes.app.presentation.itinerary.fareSheetModel
import com.bustramnantes.app.presentation.itinerary.arrivalMarginText
import com.bustramnantes.app.domain.util.journeyFare
import com.bustramnantes.app.presentation.itinerary.JourneyTimelineView
import com.bustramnantes.app.presentation.itinerary.TimelineActions
import com.bustramnantes.app.presentation.itinerary.journeyTimeline
import com.bustramnantes.app.presentation.itinerary.ResultsCountLine
import com.bustramnantes.app.presentation.itinerary.ResultsHeader
import com.bustramnantes.app.presentation.itinerary.sortsFor
import com.bustramnantes.app.presentation.itinerary.resultsCountLabel
import com.bustramnantes.app.presentation.itinerary.timeChipLabel
import com.bustramnantes.app.presentation.itineraryform.FavoriteDestination
import com.bustramnantes.app.presentation.itineraryform.ItineraryEndpoint
import com.bustramnantes.app.presentation.itineraryform.ItineraryFormContent
import com.bustramnantes.app.presentation.itineraryform.ItineraryFormUiState
import com.bustramnantes.app.presentation.search.SearchContent
import com.bustramnantes.app.presentation.search.SearchUiState
import com.bustramnantes.app.presentation.search.components.SearchField
import com.bustramnantes.app.presentation.home.HomeDisruptionsUiState
import com.bustramnantes.app.presentation.home.HomeList
import com.bustramnantes.app.presentation.home.HomeNearbyUiState
import com.bustramnantes.app.presentation.home.HomeUiState
import com.bustramnantes.app.presentation.common.theme.ThemeMode
import com.bustramnantes.app.presentation.common.utils.BoardTimeLabel
import com.bustramnantes.app.presentation.common.utils.DepartureSummary
import com.github.takahirom.roborazzi.captureRoboImage
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot harness: renders composables on the JVM (Robolectric, native graphics) at the size of
 * the design mock-ups (390 x 844 dp, 2x) in the light and the dark theme, into
 * `app/build/outputs/roborazzi/<name>-<light|dark>.png`, so a change can be looked at without a
 * device. Record only, no comparison against committed images.
 *
 * Excluded from the normal test run (see `testOptions` in `app/build.gradle.kts`):
 * `./gradlew :app:testDebugUnitTest -Pscreenshots --tests '*ScreenshotTest*'`.
 *
 * A screen is added here through its stateless content composable fed with a hand-made state, never
 * through its ViewModel (no Hilt, no network, no repository). The plain [Application] replaces the
 * app's own, whose start-up (MapLibre, WorkManager) has no place in a rendering test.
 *
 * A render is the same bytes on every run (the README / store screenshots are regenerated by the
 * pre-commit hook and must only change when the UI or the frozen samples, [ScreenshotSamples], do): `Clock.System` is
 * frozen at [SCREENSHOT_NOW] and the time zone is Europe/Paris, since the samples and the composables
 * themselves (`Clock.System.now()` default arguments) compute "dans 5 min" and "15:44" from them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private var savedTimeZone: java.util.TimeZone? = null

    @Before
    fun freezeTime() {
        savedTimeZone = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Paris"))
        val now = SCREENSHOT_NOW // read before mocking: computing it reads the clock's zone rules
        mockkObject(Clock.System)
        every { Clock.System.now() } returns now
    }

    @After
    fun unfreezeTime() {
        unmockkObject(Clock.System)
        savedTimeZone?.let(java.util.TimeZone::setDefault)
    }

    @Test
    fun sharedComponents() = screenshot("components") {
        SectionHeader("Favoris · temps réel à 10:55")
        AppCard(modifier = Modifier.padding(horizontal = 16.dp)) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                DirectionDepartureRow(
                    badge = SampleNetwork.badge("1"),
                    title = "vers François Mitterrand",
                    summary = summary(next = live("5"), following = "puis 16, 27 min"),
                )
                DirectionDepartureRow(
                    badge = SampleNetwork.badge("C1", hasDisruption = true),
                    title = "vers Gare de Chantenay",
                    summary = summary(next = theoretical("17:43"), following = null),
                )
                DirectionDepartureRow(
                    badge = SampleNetwork.badge("NC"),
                    title = "vers Commerce",
                    summary = summary(next = live("12"), following = "puis 52 min, 00:20", phantoms = listOf("11:02")),
                    blockSize = NextDepartureSize.Large,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            ChoiceChip(label = "Tout", selected = true, onClick = {})
            ChoiceChip(label = "Arrêts", selected = false, onClick = {})
            ChoiceChip(label = "Adresses", selected = false, onClick = {}, count = 4)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            ToggleChip(selected = true, onClick = {}) { Text("Tram") }
            ToggleChip(selected = false, onClick = {}) { Text("Bus") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 16.dp)) {
            TimePill(time = "10:35", isRealtime = true, isSuspectedPhantom = false)
            TimePill(time = "10:42", isRealtime = false, isSuspectedPhantom = false)
            TimePill(time = "10:51", isRealtime = false, isSuspectedPhantom = true)
        }
        IconDiscRow(
            icon = Icons.Filled.Star,
            title = "Commerce",
            onClick = {},
            iconTint = MaterialTheme.colorScheme.primary,
            subtitle = { LineBadgeStrip(lines = SAMPLE_LINES) },
        )
        IconDiscRow(icon = Icons.Filled.History, title = "12 Avenue Camus", onClick = {}, subtitle = { Text("44000 Nantes") })
    }

    @Test
    fun bottomNavigation() = screenshot("bottom-navigation") {
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        BottomNavigationBar(currentDestinationRoute = Screen.Itinerary.ROUTE_PATTERN, onTabSelected = {})
    }

    @Test
    fun accueil() = screenshot("accueil") {
        HomeList(
            state = AccueilScreenshots.content,
            disruptions = AccueilScreenshots.disruptions,
            nearby = AccueilScreenshots.nearby,
            onEvent = {}, onOpenSettings = {}, onOpenDisruptions = {}, onOpenNearbyStop = {}, onAllowLocation = {},
        )
    }

    @Test
    fun accueilEmpty() = screenshot("accueil-empty") {
        HomeList(
            state = HomeUiState.Empty,
            disruptions = HomeDisruptionsUiState(),
            nearby = HomeNearbyUiState.NeedsPermission,
            onEvent = {}, onOpenSettings = {}, onOpenDisruptions = {}, onOpenNearbyStop = {}, onAllowLocation = {},
        )
    }

    @Test
    fun accueilEdit() = screenshot("accueil-edit") {
        EditModeList(state = AccueilScreenshots.content.copy(isEditMode = true), onEvent = {})
    }

    @Test
    fun recherche() = screenshot("recherche") { searchContent(RechercheScreenshots.typed) }

    @Test
    fun rechercheVide() = screenshot("recherche-vide") { searchContent(RechercheScreenshots.empty) }

    @Test
    fun recherchePick() = screenshot("recherche-pick") { searchContent(RechercheScreenshots.pick) }

    @Composable
    private fun searchContent(state: SearchUiState) {
        Row(modifier = Modifier.padding(horizontal = 16.dp)) {
            SearchField(value = state.query, onValueChange = {}, placeholder = "Arrêt, adresse, ligne", modifier = Modifier.weight(1f))
        }
        SearchContent(
            state = state, onScopeChange = {}, onStop = {}, onAddress = {}, onRecent = {}, onDeleteRecent = {},
            onItineraryToStop = {}, onItineraryToAddress = { _, _, _ -> }, onMyPosition = {},
        )
    }

    @Test
    fun formulaire() = screenshot("formulaire") {
        val commerce = com.bustramnantes.app.domain.model.Stop("c", "Commerce", 47.21, -1.56, emptyList(), false)
        val leon = com.bustramnantes.app.domain.model.Stop("l", "Léon Jost", 47.21, -1.56, emptyList(), false)
        val rennes = com.bustramnantes.app.domain.model.Stop("r", "Rond-Point de Rennes", 47.21, -1.56, emptyList(), false)
        ItineraryFormContent(
            state = ItineraryFormUiState(
                from = ItineraryEndpoint.CurrentLocation,
                departureTimeMode = com.bustramnantes.app.presentation.common.utils.DepartureTimeMode.DEPART_AT,
                departureDateTime = kotlinx.datetime.LocalDateTime(2026, 11, 19, 17, 57),
                recentTrips = listOf(
                    com.bustramnantes.app.domain.model.RecentTrip(1, "Commerce", 0.0, 0.0, "c", "12 avenue Camus", 0.0, 0.0, null, 0),
                    com.bustramnantes.app.domain.model.RecentTrip(2, "Rond-Point de Rennes", 0.0, 0.0, "r", "Delorme", 0.0, 0.0, null, 0),
                ),
                favoriteDestinations = listOf(leon, rennes, commerce).map(::FavoriteDestination),
            ),
            onPick = {}, onSwap = {}, onTravelTimeChange = { _, _ -> }, onSearch = {},
            onRecentTrip = {}, onDeleteRecentTrip = {}, onFavoriteDestination = {},
        )
    }

    @Test
    fun resultats() = screenshot("resultats") {
        val r = ResultatsScreenshots
        ResultsHeader(
            endpoints = ItineraryEndpointsUiState(r.FROM, r.TO),
            timeLabel = timeChipLabel(r.preference, SampleNetwork.day),
            canShiftEarlier = true, canShiftLater = true,
            filtersLabel = "Filtres", filtersActive = false,
            onBack = {}, onSwap = {}, onPick = {}, onShiftEarlier = {}, onShiftLater = {}, onTimeClick = {}, onFiltersClick = {},
        )
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ResultsCountLine(resultsCountLabel(r.groups.size, r.sort), checking = false, sort = r.sort, sorts = sortsFor(false), onSort = {})
            r.groups.forEachIndexed { i, group ->
                JourneySummaryCard(
                    journey = r.journeys[group.representative], onClick = {}, highlighted = i == 0,
                    departures = group.departures, onDepartureClick = {},
                )
            }
        }
    }

    @Test
    fun trajet() = screenshot("trajet") {
        val journey = ResultatsScreenshots.detail
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            JourneyDetailHeader(journey, onCalendar = {}, onShare = {})
            androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 16.dp))
            JourneyTimelineView(nodes = journeyTimeline(journey, ResultatsScreenshots.FROM, ResultatsScreenshots.TO), actions = TimelineActions(onStopClick = {}))
        }
    }

    /**
     * The fare: a card whose summary line is too long for its two lines (the stop name is shortened,
     * the price stays), the detail's fare row, and the fare sheet of that journey (two 1h tickets).
     */
    @Test
    fun tarif() = screenshot("tarif") {
        val journey = FareScreenshots.overAnHour
        Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            JourneySummaryCard(
                journey = journey, onClick = {}, departures = FareScreenshots.overAnHourDepartures,
                arrivalNote = arrivalMarginText(12), onDepartureClick = {},
            )
            FareRow(journeyFare(journey)!!, onClick = {})
        }
        FareSheetContent(fareSheetModel(journeyFare(journey)!!, TimeZone.of("Europe/Paris")))
    }

    /** The fare sheet of a Saturday journey: a free bac and train, then the airport shuttle's ticket. */
    @Test
    fun tarifWeekEnd() = screenshot("tarif-week-end") {
        val fare = journeyFare(FareScreenshots.weekendAirport)!!
        FareRow(fare, onClick = {}, modifier = Modifier.padding(horizontal = 16.dp))
        FareSheetContent(fareSheetModel(fare, TimeZone.of("Europe/Paris")))
    }

    @Test
    fun arret() = screenshot("arret") {
        androidx.compose.material3.Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = androidx.compose.foundation.shape.RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            modifier = Modifier.weight(1f),
        ) {
            StopDetailSheetInner(uiState = ArretScreenshots.state, onEvent = {}, showMapAction = true, modifier = Modifier.padding(top = 16.dp))
        }
    }

    @Test
    fun perturbations() = screenshot("perturbations") {
        val now = SCREENSHOT_NOW
        val lines = listOf("C1", "C2", "26", "2", "23").map { SampleNetwork.line(it) }
        fun d(id: String, title: String, hours: Int, vararg l: String, startIn: Int = -1) = com.bustramnantes.app.domain.model.Disruption(
            id, title, "", null,
            listOf(com.bustramnantes.app.domain.model.DisruptionPeriod(now + kotlin.time.Duration.parse("${startIn}h"), now + kotlin.time.Duration.parse("${hours}h"))),
            l.map { com.bustramnantes.app.domain.model.DisruptionTarget("FR_NAOLIB:Line:$it", null) },
            com.bustramnantes.app.domain.model.DisruptionCause.OTHER,
        )
        val all = listOf(
            d("a", "Colis suspect secteur Commerce", 2, "C2", "2", "23"),
            d("b", "Manifestation du jeudi 19 novembre", 30, "C1"),
            d("c", "Travaux secteur Île de Nantes", 500, "26", "C2"),
            d("d", "Travaux rue Gambetta", 40, "C1"),
            d("e", "Report de l'arrêt Bonde", 300, "23"),
            d("f", "Grève", 40, "C1", "2", startIn = 20),
        )
        DisruptionsContent(
            state = com.bustramnantes.app.presentation.disruptions.DisruptionsViewModel.build(all, lines, emptyList(), null, false, null, null, now)
                .copy(hasFavorites = true, mineCount = 2),
            onEvent = {},
            modifier = Modifier.weight(1f),
        )
    }

    @Test
    fun ligne() = screenshot("ligne") {
        val t1 = SampleNetwork.line("1", "François Mitterrand - Jamet").copy(directions = listOf(com.bustramnantes.app.domain.model.Direction("0", "Jamet"), com.bustramnantes.app.domain.model.Direction("1", "François Mitterrand")),
        )
        val others = listOf(
            SampleNetwork.line("C1"),
            SampleNetwork.line("2"),
        )
        val stops = listOf("Mitterrand", "Bourgonnière", "Romanet", "Commerce", "Bouffay", "Duchesse Anne", "Gare Nord").mapIndexed { i, name ->
            com.bustramnantes.app.presentation.line.LineStopRow(
                com.bustramnantes.app.domain.model.Stop("s$i", name, 0.0, 0.0, emptyList(), true),
                if (name == "Commerce") others else if (i % 3 == 0) others.take(1) else emptyList(),
            )
        }
        androidx.compose.material3.Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = Modifier.weight(1f)) {
            com.bustramnantes.app.presentation.line.LineDetailContent(
                state = com.bustramnantes.app.presentation.line.LineDetailUiState(line = t1, stops = stops, isLoading = false),
                onDirection = {}, onDisruption = {}, onStopClick = {},
            )
        }
    }

    @Test
    fun reglages() = screenshot("reglages") {
        Column(modifier = Modifier.weight(1f)) {
            com.bustramnantes.app.presentation.settings.SettingsContent(
                uiState = com.bustramnantes.app.presentation.settings.SettingsUiState(
                    dynamicColorAvailable = true,
                    stopsCacheTimestamp = System.currentTimeMillis() - 3_600_000,
                    linesCacheTimestamp = System.currentTimeMillis() - 3_600_000,
                    favoritesCount = 4,
                    appVersionName = "1.0.3",
                ),
                isDebugBuild = false,
                onEvent = {},
            )
        }
    }

    @Test
    fun horaires() = screenshot("horaires") {
        val entries = (5..23).flatMap { h ->
            listOf(7, 22, 37, 52).map { m ->
                com.bustramnantes.app.domain.model.TimetableEntry(kotlinx.datetime.LocalTime(h, m), false, if (m == 52 && h > 20) "Haluchère" else null)
            }
        } + listOf(com.bustramnantes.app.domain.model.TimetableEntry(kotlinx.datetime.LocalTime(0, 15), true, null))
        val state = com.bustramnantes.app.presentation.timetable.TimetableUiState(
            stopName = "Commerce", lineNumber = "C1", lineColor = "#${SampleNetwork.color("C1")}", lineTextColor = "#${SampleNetwork.textColor("C1")}",
            directionName = "Gare de Chantenay", date = SampleNetwork.day, isLoading = false,
            hoursGrouped = com.bustramnantes.app.presentation.timetable.groupIntoHourBlocks(entries),
            destinationLabels = listOf("Gare de Chantenay", "Haluchère"),
        )
        Row(modifier = Modifier.padding(horizontal = 16.dp)) { com.bustramnantes.app.presentation.timetable.TimetableTitle(state) }
        Column(modifier = Modifier.weight(1f)) {
            com.bustramnantes.app.presentation.timetable.TimetableContent(uiState = state, onDateClick = {}, onRetry = {})
        }
    }

    @Test
    fun widgetConfig() = screenshot("widget-config") {
        fun fav(id: String, stop: String, line: String, dir: String) =
            com.bustramnantes.app.domain.model.Favorite(id, com.bustramnantes.app.domain.model.FavoriteType.STOP_LINE_DIRECTION, "s$id", stop, "FR_NAOLIB:Line:$line", line, SampleNetwork.color(line), SampleNetwork.textColor(line), "0", dir, 0, 0)
        Column(modifier = Modifier.weight(1f)) {
            com.bustramnantes.app.widget.FavoriteStopWidgetConfigScreen(
                favorites = listOf(fav("1", "Léon Jost", "26", "Hôtel de Région"), fav("2", "Commerce", "1", "Jamet"), fav("3", "Rond-Point de Rennes", "C2", "Gare Sud")),
                onFavoriteSelected = {},
                modesByLineId = mapOf("FR_NAOLIB:Line:1" to com.bustramnantes.app.domain.model.TransportMode.TRAM),
            )
        }
    }

    /** Renders [content] on the screen's ground in both themes and saves `<name>-light/dark.png`. */
    private fun screenshot(name: String, content: @Composable ColumnScope.() -> Unit) {
        var themeMode by mutableStateOf(ThemeMode.LIGHT)
        compose.mainClock.autoAdvance = false // the live dot animates forever
        compose.setContent {
            BusEtTramTheme(themeMode = themeMode) {
                // A Surface, as a screen's Scaffold would be: it sets the content colour too.
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 16.dp),
                        content = content,
                    )
                }
            }
        }
        listOf(ThemeMode.LIGHT to "light", ThemeMode.DARK to "dark").forEach { (mode, suffix) ->
            // Written on the UI thread and applied at once, so the next frames recompose in that theme.
            compose.runOnUiThread {
                themeMode = mode
                Snapshot.sendApplyNotifications()
            }
            compose.mainClock.advanceTimeBy(FRAME_ADVANCE_MS)
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name-$suffix.png")
        }
    }

    internal companion object {
        /**
         * The instant every screenshot is taken at: [ScreenshotSamples.NOW_HOUR] (17:28) on the
         * samples' day ([SampleNetwork.day]), just before the itinerary search.
         */
        val SCREENSHOT_NOW: Instant by lazy { SampleNetwork.instant(ScreenshotSamples.NOW_HOUR, ScreenshotSamples.NOW_MINUTE) }

        /** Lets the composition settle (and the live dot's rings show) before a capture. */
        const val FRAME_ADVANCE_MS = 500L

        val SAMPLE_LINES = listOf(
            SampleNetwork.line("2"),
            SampleNetwork.line("C1"),
            SampleNetwork.line("1"),
            SampleNetwork.line("23"),
            SampleNetwork.line("NC"),
        )

        fun live(minutes: String) = BoardTimeLabel(minutes, "min", "10:00", minutes.toLong(), isRealtime = true, isSuspectedPhantom = false)

        fun theoretical(clock: String) = BoardTimeLabel(clock, null, clock, 90, isRealtime = false, isSuspectedPhantom = false)

        fun summary(next: BoardTimeLabel, following: String?, phantoms: List<String> = emptyList()) = DepartureSummary(
            next = next,
            following = emptyList(),
            phantomsBefore = phantoms,
            followingText = following,
            theoreticalOnly = !next.isRealtime,
        )
    }
}
