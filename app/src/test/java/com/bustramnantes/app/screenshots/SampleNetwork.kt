package com.bustramnantes.app.screenshots

import com.bustramnantes.app.domain.model.Line
import com.bustramnantes.app.presentation.common.components.BadgeSpec
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * [ScreenshotTest]'s view of the network: the lines and the day of [ScreenshotSamples], data frozen
 * from the seed network by [ScreenshotSamplesGenerator]. Static on purpose: a new timetable or seed
 * never changes a screenshot; only the UI, or a deliberate run of the generator, does. Never type a
 * colour or a journey by hand (typed hex codes had C1 red and 26 light green): add the line to the
 * generator's list and run it.
 */
internal object SampleNetwork {
    /** The screenshots' day. */
    val day: LocalDate get() = ScreenshotSamples.DAY

    /** [day] at [hour]:[minute], Nantes time. */
    fun at(hour: Int, minute: Int): LocalDateTime = LocalDateTime(day.year, day.month, day.dayOfMonth, hour, minute)

    /** [at] as an instant. */
    fun instant(hour: Int, minute: Int): Instant = at(hour, minute).toInstant(TimeZone.of("Europe/Paris"))

    /** Line [shortName] as the samples use it: real colours and mode, [longName], no directions. */
    fun line(shortName: String, longName: String = ""): Line =
        requireNotNull(ScreenshotSamples.LINES.firstOrNull { it.shortName == shortName }) {
            "Line $shortName is not in ScreenshotSamples: add it to ScreenshotSamplesGenerator.LINES and run the generator"
        }.copy(longName = longName)

    /** Colour of line [shortName], hex without `#` (as [Line.color] and `Favorite.lineColor`). */
    fun color(shortName: String): String = line(shortName).color

    /** Text colour of line [shortName], hex without `#`. */
    fun textColor(shortName: String): String = line(shortName).textColor

    /** A departure-row badge for line [shortName] (colours WITH `#`, as [BadgeSpec] takes them). */
    fun badge(shortName: String, hasDisruption: Boolean = false): BadgeSpec = line(shortName).let {
        BadgeSpec(it.shortName, "#${it.color}", "#${it.textColor}", it.mode, hasDisruption)
    }
}
