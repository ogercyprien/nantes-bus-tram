package com.bustramnantes.transit.fares

import com.bustramnantes.transit.gtfs.CsvReader
import com.bustramnantes.transit.gtfs.GtfsSource
import com.bustramnantes.transit.gtfs.column
import com.bustramnantes.transit.gtfs.requireColumn
import java.math.BigDecimal

/**
 * One GTFS (fares v1) fare: [priceCents] in [currency], [transferDurationSeconds] (null = no
 * limit) and the [routes] `fare_rules.txt` gives it, sorted.
 */
data class GtfsFare(
    val id: String,
    val priceCents: Int,
    val currency: String,
    val transferDurationSeconds: Int?,
    val routes: List<String>,
)

/**
 * The fares of a GTFS feed (`fare_attributes.txt` + `fare_rules.txt`), sorted by id; empty when
 * the feed has none. Read by `buildSeed` / `verifySeed` to record the Naolib fares in the seed
 * manifest, against which [NaolibFares] is checked.
 */
object GtfsFares {
    fun read(source: GtfsSource): List<GtfsFare> {
        val attributes = source.open("fare_attributes.txt")?.use { stream ->
            val csv = CsvReader.of(stream)
            val id = csv.requireColumn("fare_id")
            val price = csv.requireColumn("price")
            val currency = csv.requireColumn("currency_type")
            val transfer = csv.column("transfer_duration")
            buildList<GtfsFare> {
                csv.forEachRow { row ->
                    add(
                        GtfsFare(
                            id = row[id],
                            priceCents = BigDecimal(row[price].trim()).movePointRight(2).intValueExact(),
                            currency = row[currency],
                            transferDurationSeconds = if (transfer < 0) null else row[transfer].trim().toIntOrNull(),
                            routes = emptyList(),
                        ),
                    )
                }
            }
        } ?: return emptyList()
        val routes = HashMap<String, MutableSet<String>>()
        source.open("fare_rules.txt")?.use { stream ->
            val csv = CsvReader.of(stream)
            val fare = csv.requireColumn("fare_id")
            val route = csv.column("route_id")
            csv.forEachRow { row ->
                val r = if (route < 0) "" else row[route]
                if (r.isNotEmpty()) routes.getOrPut(row[fare]) { sortedSetOf() } += r
            }
        }
        return attributes
            .map { it.copy(routes = routes[it.id].orEmpty().sorted()) }
            .sortedBy { it.id }
    }
}
