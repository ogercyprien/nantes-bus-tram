package com.bustramnantes.app.domain.util

import com.bustramnantes.app.domain.model.Disruption
import com.bustramnantes.app.domain.model.DisruptionCause
import com.bustramnantes.app.domain.model.DisruptionPeriod
import kotlin.time.Duration.Companion.hours
import kotlinx.datetime.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Incident or works, on the notices of the Okina fixture (`transit/src/test/resources/okina/
 * alerts.pb`, after `ServiceAlerts.clean`): title, GTFS-RT cause and the hours of its period, as
 * decoded. 6 incidents, 25 works - the split a reader makes.
 */
class DisruptionKindTest {

    private val now = Instant.parse("2026-10-12T09:00:00Z")

    private val fixture = listOf(
        Triple("Travaux quais Langlois et Jean Bart à Basse Indre", 1, 8007),
        Triple("Trail de Chantenay", 1, 7),
        Triple("Travaux allée de la Bourgonnière - St Herblain", 1, 1454),
        Triple("Travaux entre Hôtel Dieu et 8 Mai", 1, 335),
        Triple("Travaux de nuit Haluchère - Beaujoire", 1, 29),
        Triple("Manifestation du mardi 13 octobre", 5, 12),
        Triple("Travaux d'aménagement des nouvelles lignes secteur Ile de Nantes", 1, 2947),
        Triple("Travaux Route du Vignoble à VERTOU", 1, 7290),
        Triple("Report de l’arrêt Bonde", 1, 754),
        Triple("Travaux de nuit Souillarderie-Beaujoire/Babinière", 1, 29),
        Triple("Report de l'arrêt Hôtel Dieu", 1, 426),
        Triple("Travaux à l'arrêt Picabia", 1, 8914),
        Triple("Travaux rue Gambetta", 1, 43),
        Triple("Travaux rue Sully", 1, 43),
        Triple("Travaux rue du Bois Briand à Ste Luce", 1, 1383),
        Triple("Travaux rue Lindbergh - Bouguenais", 10, 5467),
        Triple("Travaux rue Marie Curie - St Sébastien/Loire", 1, 279),
        Triple("Travaux av. de la Baraudière - St Herblain", 1, 1601),
        Triple("Travaux rue Théodore Brossaud à Rezé", 1, 1171),
        Triple("Travaux rue de la Souillarderie - Nantes", 1, 1461),
        Triple("Travaux rues du Seil et Abbé Grégoire à Rezé", 10, 4775),
        Triple("Circulation difficile Centre de Thouaré", 1, 2),
        Triple("Travaux boulevard de l'Estuaire", 1, 6430),
        Triple("Travaux rue du Général de Gaulle à Vertou", 1, 2923),
        Triple("Travaux rue du Général De Gaulle à Vertou", 1, 1767),
        Triple("Travaux bd du Général de Gaulle à Rezé", 1, 4482),
        Triple("Travaux rue Abbé Grégoire à Rezé", 1, 8010),
        Triple("Manifestation routiers secteur Belle Etoile", 5, 16),
        Triple("Mouvement lycéens du 12/10", 5, 16),
        Triple("Travaux av. Robert Chasteland - Orvault", 1, 6906),
        Triple("Circulation difficile Centre de Thouaré", 1, 15),
        Triple("Travaux rue Charles de Gaulle - St-Jean de Boiseau", 1, 18),
    )

    private fun notice(title: String, cause: Int, hours: Int) = Disruption(
        id = title, title = title, descriptionHtml = "", url = null,
        periods = listOf(DisruptionPeriod(now - 1.hours, now - 1.hours + hours.hours)),
        targets = emptyList(),
        cause = when (cause) { 10 -> DisruptionCause.CONSTRUCTION; 5 -> DisruptionCause.DEMONSTRATION; else -> DisruptionCause.OTHER },
    )

    @Test
    fun `the fixture splits into the incidents a reader sees`() {
        val incidents = fixture.map { (t, c, h) -> notice(t, c, h) }.filter { it.kind(now) == DisruptionKind.INCIDENT }.map { it.title }
        assertEquals(
            listOf(
                "Trail de Chantenay",
                "Manifestation du mardi 13 octobre",
                "Circulation difficile Centre de Thouaré",
                "Manifestation routiers secteur Belle Etoile",
                "Mouvement lycéens du 12/10",
                "Circulation difficile Centre de Thouaré",
            ),
            incidents,
        )
    }

    @Test
    fun `short works are works by their title, long notices by their duration, construction by its cause`() {
        assertEquals(DisruptionKind.WORKS, notice("Travaux de nuit", 1, 6).kind(now))
        assertEquals(DisruptionKind.WORKS, notice("Déviation ligne 23", 1, 6).kind(now))
        assertEquals(DisruptionKind.WORKS, notice("Arrêt non desservi", 1, 72).kind(now))
        assertEquals(DisruptionKind.WORKS, notice("Fermeture", 10, 2).kind(now))
        assertEquals(DisruptionKind.INCIDENT, notice("Accident", 1, 3).kind(now))
    }
}
