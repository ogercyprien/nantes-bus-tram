package com.bustramnantes.transit.fares

/**
 * Naolib's fares for an occasional rider (tickets, no subscription), **valid as of 2026-07-01**.
 * Prices change on 1 July: check them each year on the official page
 * https://naolib.fr/fr/tarifs/transports-en-commun/tickets (open data: the yearly dataset
 * https://data.nantesmetropole.fr/explore/dataset/244400404_transports-en-commun-naolib-tarifs-01072026/,
 * "Ticket unité" / "Ticket Navette Aéroport").
 *
 * The Naolib GTFS carries the same prices (`fare_attributes.txt`, `fare_rules.txt`): `buildSeed`
 * records them in `transit/seed/seed-manifest.json` (`fares`) and `FaresManifestTest` fails when they
 * no longer match these constants or when a line gets another fare - the daily seed refresh then
 * opens a draft PR listing that failure. Rules the GTFS can't express (free weekends, free bacs) are
 * in the app's `journeyFare`; SOURCES.md §6d lists the sources.
 */
object NaolibFares {
    /** Ticket 1h, valid as of 2026-07-01 (GTFS `FR_NAOLIB:Fare:TICKET_UNITE`). */
    const val ONE_HOUR_CENTS = 180

    /** Ticket Navette Aéroport, valid as of 2026-07-01 (GTFS `FR_NAOLIB:Fare:NAVETTE_AEROPORT`). */
    const val AIRPORT_CENTS = 1000

    /** A ticket's validity from its first validation (GTFS `transfer_duration`), in seconds. */
    const val VALIDITY_SECONDS = 3600

    /** The airport shuttle (Aéroport - Hôtel Dieu), the only line with its own fare. */
    const val AIRPORT_LINE_ID = "FR_NAOLIB:Line:NA"

    /** The GTFS fare ids of the two tickets. */
    const val ONE_HOUR_FARE_ID = "FR_NAOLIB:Fare:TICKET_UNITE"
    const val AIRPORT_FARE_ID = "FR_NAOLIB:Fare:NAVETTE_AEROPORT"

    /** Every fare, for riders (opened from the journey's fare sheet). */
    const val FARES_PAGE_URL = "https://naolib.fr/fr/tarifs/transports-en-commun"

    /** Where these prices were taken from (see the class comment). */
    const val PRICES_SOURCE_URL = "https://naolib.fr/fr/tarifs/transports-en-commun/tickets"
}
