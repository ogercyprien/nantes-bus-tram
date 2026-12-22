package com.bustramnantes.transit

import com.bustramnantes.transit.fares.GtfsFare
import com.bustramnantes.transit.fares.GtfsFares
import com.bustramnantes.transit.fares.NaolibFares
import com.bustramnantes.transit.gtfs.GtfsSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The hard-coded prices ([NaolibFares], valid as of 2026-07-01) against the fares of the seed's
 * Naolib GTFS, recorded by `buildSeed` in `transit/seed/seed-manifest.json` (`fares`). When a new
 * GTFS publication changes a price or gives a line a fare of its own, the daily seed refresh
 * rebuilds the manifest and this test fails in its PR: check
 * ${NaolibFares.PRICES_SOURCE_URL} and update [NaolibFares] (and the app's `journeyFare` for a new
 * special line).
 */
class FaresManifestTest {
    private val manifest = Json.parseToJsonElement(File("../transit/seed/seed-manifest.json").readText()).jsonObject
    private val fares = manifest["fares"]!!.jsonArray.map { it.jsonObject }.associateBy { it["id"]!!.jsonPrimitive.content }

    private val update = "Naolib's GTFS fares changed: check ${NaolibFares.PRICES_SOURCE_URL} and update " +
        "transit/.../fares/NaolibFares.kt (and the app's journeyFare for a new special line)"

    @Test
    fun `the GTFS has exactly the two known fares`() {
        assertEquals(update, setOf(NaolibFares.ONE_HOUR_FARE_ID, NaolibFares.AIRPORT_FARE_ID), fares.keys)
    }

    @Test
    fun `the 1h ticket's price and validity are the hard-coded ones`() {
        val fare = fares.getValue(NaolibFares.ONE_HOUR_FARE_ID)
        assertEquals(update, NaolibFares.ONE_HOUR_CENTS, fare.cents())
        assertEquals(update, "EUR", fare["currency"]!!.jsonPrimitive.content)
        assertEquals(update, NaolibFares.VALIDITY_SECONDS, fare["transferDurationSeconds"]!!.jsonPrimitive.int)
    }

    @Test
    fun `the airport shuttle's price and validity are the hard-coded ones`() {
        val fare = fares.getValue(NaolibFares.AIRPORT_FARE_ID)
        assertEquals(update, NaolibFares.AIRPORT_CENTS, fare.cents())
        assertEquals(update, "EUR", fare["currency"]!!.jsonPrimitive.content)
        assertEquals(update, NaolibFares.VALIDITY_SECONDS, fare["transferDurationSeconds"]!!.jsonPrimitive.int)
    }

    @Test
    fun `only the airport shuttle has a fare other than the 1h ticket`() {
        val oneHour = fares.getValue(NaolibFares.ONE_HOUR_FARE_ID)
        assertTrue(update, oneHour["allOtherRoutes"]?.jsonPrimitive?.boolean == true)
        val airportRoutes = fares.getValue(NaolibFares.AIRPORT_FARE_ID)["routes"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(update, listOf(NaolibFares.AIRPORT_LINE_ID), airportRoutes)
    }

    @Test
    fun `GTFS fares are read from fare_attributes and fare_rules`() {
        val files = mapOf(
            "fare_attributes.txt" to "fare_id,price,currency_type,payment_method,transfers,agency_id,transfer_duration\n" +
                "\"B\",10.0,\"EUR\",1,,,3600\n\"A\",1.8,\"EUR\",1,,,\n",
            "fare_rules.txt" to "fare_id,route_id,origin_id,destination_id,contains_id\n" +
                "\"A\",\"r2\",,,\n\"B\",\"r3\",,,\n\"A\",\"r1\",,,\n\"A\",,z1,,\n",
        )
        val source = GtfsSource { name -> files[name]?.byteInputStream() }
        assertEquals(
            listOf(
                GtfsFare("A", 180, "EUR", null, listOf("r1", "r2")),
                GtfsFare("B", 1000, "EUR", 3600, listOf("r3")),
            ),
            GtfsFares.read(source),
        )
        assertEquals(emptyList<GtfsFare>(), GtfsFares.read { null })
    }

    private fun JsonObject.cents() = this["priceCents"]!!.jsonPrimitive.int
}
