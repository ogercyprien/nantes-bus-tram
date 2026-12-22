package com.bustramnantes.app.screenshots

import com.bustramnantes.app.domain.model.ItineraryTimePreference
import com.bustramnantes.app.domain.model.Journey
import com.bustramnantes.app.presentation.itinerary.ItinerarySort
import com.bustramnantes.app.presentation.itinerary.ResultGroup
import com.bustramnantes.app.presentation.itinerary.resultGroups
import kotlinx.datetime.TimeZone

/**
 * The itinerary screenshots (results list and journey detail, also store images 1 and 4): ONE
 * search, the journeys the app's planner gave for it on the seed network, frozen in
 * [ScreenshotSamples] by [ScreenshotSamplesGenerator] (real time as the check would show it at
 * [ScreenshotTest.SCREENSHOT_NOW]). Commerce to Haluchère at 17:30: tram 1 direct, or tram 1 to the
 * station and the tram-train C7.
 */
internal object ResultatsScreenshots {
    const val FROM = ScreenshotSamples.FROM
    const val TO = ScreenshotSamples.TO
    private val zone = TimeZone.of("Europe/Paris")

    val preference: ItineraryTimePreference.DepartAt by lazy {
        ItineraryTimePreference.DepartAt(SampleNetwork.at(ScreenshotSamples.DEPART_HOUR, ScreenshotSamples.DEPART_MINUTE))
    }

    val sort = ItinerarySort.DEPARTURE

    val journeys: List<Journey> get() = ScreenshotSamples.JOURNEYS

    /** The cards, as the results screen builds them. */
    val groups: List<ResultGroup> by lazy { resultGroups(journeys, sort, zone) }

    /** The journey of the detail screenshot: the first with a transfer (it shows more of the timeline). */
    val detail: Journey by lazy { journeys.firstOrNull { it.transferCount > 0 } ?: journeys.first() }
}
