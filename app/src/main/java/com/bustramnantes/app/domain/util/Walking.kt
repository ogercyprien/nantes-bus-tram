package com.bustramnantes.app.domain.util

import kotlin.math.ceil

/** Walking speed of the itinerary planner: 4 km/h, in metres per minute. */
const val WALK_METERS_PER_MINUTE = 66.7

/** Crow-fly to street distance, the planner's convention when no street path is known. */
const val CROW_FLY_DETOUR = 1.3

/**
 * Minutes to walk to a point [distanceMeters] away as the crow flies: crow-fly x 1.3 at 4 km/h,
 * rounded up (the convention of the itinerary planner, used by Accueil's "À proximité"). At least
 * 1 minute for any distance above zero.
 */
fun walkMinutes(distanceMeters: Int): Int =
    if (distanceMeters <= 0) 0 else ceil(distanceMeters * CROW_FLY_DETOUR / WALK_METERS_PER_MINUTE).toInt()
