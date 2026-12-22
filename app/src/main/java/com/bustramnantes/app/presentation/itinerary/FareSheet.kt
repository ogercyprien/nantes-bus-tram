package com.bustramnantes.app.presentation.itinerary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.JourneySection
import com.bustramnantes.app.domain.util.FareTicket
import com.bustramnantes.app.domain.util.FreeReason
import com.bustramnantes.app.domain.util.JourneyFare
import com.bustramnantes.app.domain.util.fareNote
import com.bustramnantes.app.domain.util.formatEuros
import com.bustramnantes.app.domain.util.formatFare
import com.bustramnantes.app.presentation.common.components.AppModalBottomSheet
import com.bustramnantes.app.presentation.common.theme.extendedColors
import com.bustramnantes.app.presentation.common.theme.tabular
import com.bustramnantes.app.presentation.itinerary.share.transitLabel
import com.bustramnantes.transit.fares.NaolibFares
import kotlinx.datetime.TimeZone

/** One line of the fare sheet: [title] ("Ticket 1h"), [price] ("1,80 €"), [detail] (which rides). */
data class FareSheetRow(val title: String, val price: String, val detail: String)

/** The fare sheet's text, from a [JourneyFare] ([fareSheetModel], pure). */
data class FareSheetModel(
    /** "1,80 €" / "Gratuit". */
    val total: String,
    /** "1 ticket 1h", "2 tickets 1h", "Ticket Navette Aéroport + 1 ticket 1h", "Aucun ticket". */
    val summary: String,
    val tickets: List<FareSheetRow>,
    val free: List<FareSheetRow>,
    val rules: List<String>,
    val footer: String,
)

/**
 * The fare sheet's text for [fare]: one row per ticket to buy ("Ticket 1h · 1,80 € · À valider en
 * montant dans le Tram 1 à 17:41, valable aussi dans le Bus 23"), one per reason some rides are
 * free, the short rules and the "as of" footer. Times in [zone] (the phone's, like every time shown).
 */
fun fareSheetModel(fare: JourneyFare, zone: TimeZone = TimeZone.currentSystemDefault()): FareSheetModel {
    fun names(rides: List<JourneySection.Transit>) = rides.map(::transitLabel).distinct().joinToString(", ")
    val tickets = fare.tickets.map { use ->
        val boarding = "À valider en montant dans le ${transitLabel(use.validatedOn)} à ${formatClockTime(use.validatedOn.departureTime, zone)}"
        val others = use.rides.drop(1)
        FareSheetRow(
            title = when (use.ticket) {
                FareTicket.ONE_HOUR -> "Ticket 1h"
                FareTicket.AIRPORT -> "Ticket Navette Aéroport"
            },
            price = formatEuros(use.ticket.cents),
            detail = boarding + if (others.isEmpty()) "" else ", valable aussi dans le ${names(others)}",
        )
    }
    val free = fare.freeReasons.map { reason ->
        val rides = fare.freeRides.filter { it.reason == reason }.map { it.ride }
        when (reason) {
            FreeReason.WEEKEND -> FareSheetRow(
                title = "Gratuit le week-end",
                price = "Gratuit",
                detail = "${names(rides)} : le réseau est gratuit le samedi et le dimanche, TER compris, sauf la Navette Aéroport",
            )
            FreeReason.BAC -> FareSheetRow(
                title = "Bacs de Loire",
                price = "Gratuit",
                detail = "${names(rides)} : les bacs sont toujours gratuits",
            )
        }
    }
    val oneHour = fare.tickets.count { it.ticket == FareTicket.ONE_HOUR }
    val airport = fare.tickets.count { it.ticket == FareTicket.AIRPORT }
    val summary = listOfNotNull(
        airport.takeIf { it > 0 }?.let { if (it == 1) "Ticket Navette Aéroport" else "$it tickets Navette Aéroport" },
        oneHour.takeIf { it > 0 }?.let { if (it == 1) "1 ticket 1h" else "$it tickets 1h" },
    ).joinToString(" + ").ifEmpty { "Aucun ticket" }
    return FareSheetModel(
        total = formatFare(fare),
        summary = summary,
        tickets = tickets,
        free = free,
        rules = listOf(
            "Un ticket est valable 1\u00A0h à partir de sa première validation, correspondances comprises.",
            "Validez-le à chaque montée.",
            "Dans le TER et le tram-train entre deux gares de la métropole, c'est le même ticket : validez-le en gare.",
            "La Navette Aéroport a son propre ticket (${formatEuros(NaolibFares.AIRPORT_CENTS)}), valable 1\u00A0h sur tout le réseau.",
        ),
        footer = "Tarifs au 1er juillet 2026, plein tarif, sans abonnement.",
    )
}

/**
 * The journey detail's fare row, under the header: "Tarif · 1,80 €" (ticket icon), with [fareNote]
 * on a second line when the fare isn't one plain 1h ticket ("2 tickets 1h : le trajet dépasse une
 * heure"); a chevron and [onClick] (the [FareSheet]) when given - none in the shared image.
 */
@Composable
fun FareRow(fare: JourneyFare, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val note = fareNote(fare)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Détail du tarif", onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
    ) {
        Icon(
            Icons.Outlined.ConfirmationNumber,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                text = "Tarif · ${formatFare(fare)}",
                style = MaterialTheme.typography.bodyMedium.tabular(),
                fontWeight = FontWeight.SemiBold,
                color = if (fare.isFree) MaterialTheme.extendedColors.liveText else MaterialTheme.colorScheme.onSurface,
            )
            note?.let {
                Text(text = it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onClick != null) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
            )
        }
    }
}

/** The fare explained ([fareSheetModel]) in a sheet, with a link to every fare on naolib.fr. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FareSheet(fare: JourneyFare, onDismiss: () -> Unit) {
    AppModalBottomSheet(onDismiss = onDismiss, title = "Tarif") {
        FareSheetContent(fareSheetModel(fare), modifier = Modifier.verticalScroll(rememberScrollState()))
    }
}

/** The sheet's body (stateless; the screenshot harness renders it). */
@Composable
fun FareSheetContent(model: FareSheetModel, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Column(modifier = modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = model.total,
                style = MaterialTheme.typography.headlineSmall.tabular(),
                fontWeight = FontWeight.Bold,
                color = if (model.tickets.isEmpty()) MaterialTheme.extendedColors.liveText else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = model.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 10.dp, bottom = 3.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) {
            (model.tickets + model.free).forEach { row -> FareSheetRowView(row) }
        }
        HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            model.rules.forEach { rule ->
                Text(text = rule, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            text = model.footer,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
        TextButton(
            onClick = { runCatching { uriHandler.openUri(NaolibFares.FARES_PAGE_URL) } },
            modifier = Modifier.padding(top = 4.dp),
        ) {
            Text("Tous les tarifs sur naolib.fr")
            Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                modifier = Modifier.padding(start = 6.dp).size(16.dp),
            )
        }
    }
}

@Composable
private fun FareSheetRowView(row: FareSheetRow) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = row.price,
                style = MaterialTheme.typography.titleSmall.tabular(),
                fontWeight = FontWeight.SemiBold,
                color = if (row.price == "Gratuit") MaterialTheme.extendedColors.liveText else MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(text = row.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
