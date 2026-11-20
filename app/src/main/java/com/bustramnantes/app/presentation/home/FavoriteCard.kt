package com.bustramnantes.app.presentation.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.Favorite
import com.bustramnantes.app.domain.model.FavoriteType
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.domain.util.DepartureGroup
import com.bustramnantes.app.presentation.common.components.AppCard
import com.bustramnantes.app.presentation.common.components.AppCardShape
import com.bustramnantes.app.presentation.common.components.BadgeSpec
import com.bustramnantes.app.presentation.common.components.DirectionDepartureRow
import com.bustramnantes.app.presentation.common.components.DisruptionAmber
import com.bustramnantes.app.presentation.common.components.LineBadgeSize
import com.bustramnantes.app.presentation.common.components.LineBadgeWithAlert
import com.bustramnantes.app.presentation.common.components.NextDepartureBlock
import com.bustramnantes.app.presentation.common.components.NextDepartureSize
import com.bustramnantes.app.presentation.common.theme.extendedColors
import com.bustramnantes.app.presentation.common.utils.END_OF_SERVICE_LABEL
import com.bustramnantes.app.presentation.common.utils.summarizeDepartures
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/**
 * A favourite on Accueil, on an [AppCard], laid out by its scope:
 * - a line + direction: one row, the line badge, the stop name over "vers Gare Sud", and the next
 *   departure in large ([NextDepartureSize.Large]);
 * - a line: the badge and the stop name, then one compact row per direction ("vers …", medium
 *   time block), a direction with nothing to come saying so;
 * - a whole stop: the stop name, then one row per line + direction with its badge, the
 *   [STOP_CARD_MAX_ROWS] soonest, then "+ n autres directions" (the stop sheet has them all).
 *
 * Then the most relevant disruption notice in one line ("… et 2 autres"). Tap = the stop sheet;
 * long-press = a menu (Voir l'arrêt / Modifier / Réorganiser / Supprimer) dropped under the card
 * so it doesn't cover it; "Réorganiser" enters Accueil's edit mode.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FavoriteCard(
    card: FavoriteCardUiState,
    isMenuOpen: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    now: Instant = Clock.System.now(),
) {
    val favorite = card.favorite
    val accessibleDescription = accessibleCardDescription(card, now)

    Box(modifier = modifier.fillMaxWidth()) {
        AppCard(
            modifier = Modifier
                .fillMaxWidth()
                .clip(AppCardShape)
                .combinedClickable(
                    onClick = { onEvent(HomeEvent.CardClicked(favorite.id)) },
                    onLongClick = { onEvent(HomeEvent.CardLongPressed(favorite.id)) },
                )
                .semantics(mergeDescendants = true) { contentDescription = accessibleDescription },
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                when (favorite.type) {
                    FavoriteType.STOP_LINE_DIRECTION -> DirectionFavoriteBody(card, now)
                    FavoriteType.STOP_LINE -> LineFavoriteBody(card, now)
                    FavoriteType.STOP -> StopFavoriteBody(card, now)
                }
                card.disruptions.firstOrNull()?.let { first ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            tint = DisruptionAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = first.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.extendedColors.warningText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
                        )
                        otherDisruptionsText(card.disruptions)?.let { others ->
                            Text(
                                text = others,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        DropdownMenu(
            expanded = isMenuOpen,
            onDismissRequest = { onEvent(HomeEvent.CardMenuDismissed) },
            offset = DpOffset(x = 16.dp, y = 4.dp),
        ) {
            DropdownMenuItem(
                text = { Text("Voir l'arrêt") },
                leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                onClick = { onEvent(HomeEvent.ViewStopClicked(favorite.id)) },
            )
            DropdownMenuItem(
                text = { Text("Modifier") },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = { onEvent(HomeEvent.EditFavoriteClicked(favorite.id)) },
            )
            DropdownMenuItem(
                text = { Text("Réorganiser") },
                leadingIcon = { Icon(Icons.Filled.SwapVert, contentDescription = null) },
                onClick = { onEvent(HomeEvent.EditModeEntered) },
            )
            DropdownMenuItem(
                text = { Text("Supprimer") },
                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null) },
                onClick = { onEvent(HomeEvent.DeleteFavoriteClicked(favorite.id)) },
            )
        }
    }
}

/** One direction of one line: badge, name over "vers …", the next departure in large. */
@Composable
private fun DirectionFavoriteBody(card: FavoriteCardUiState, now: Instant) {
    val favorite = card.favorite
    val group = card.groups.firstOrNull()
    Row(verticalAlignment = Alignment.CenterVertically) {
        FavoriteLineBadge(card)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            StopNameText(favorite.stopName)
            (favorite.directionName ?: group?.direction?.name ?: favorite.direction)?.let { direction ->
                Text(
                    text = "vers $direction",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (card.isError) {
            UnavailableText()
        } else {
            NextDepartureBlock(
                summary = summarizeDepartures(group?.departures.orEmpty(), now, directionName = group?.direction?.name),
                size = NextDepartureSize.Large,
            )
        }
    }
}

/** A line, both directions: badge + name, then one compact row per direction. */
@Composable
private fun LineFavoriteBody(card: FavoriteCardUiState, now: Instant) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FavoriteLineBadge(card)
        Spacer(Modifier.width(12.dp))
        StopNameText(card.favorite.stopName, modifier = Modifier.weight(1f))
    }
    when {
        card.isError -> UnavailableText(modifier = Modifier.padding(top = 8.dp))
        card.groups.isEmpty() -> EndOfServiceLine()
        else -> card.groups.forEach { group -> GroupRow(group, card, now, withBadge = false) }
    }
}

/** A whole stop: name, then the soonest line + direction rows with their badges. */
@Composable
private fun StopFavoriteBody(card: FavoriteCardUiState, now: Instant) {
    StopNameText(card.favorite.stopName)
    when {
        card.isError -> UnavailableText(modifier = Modifier.padding(top = 8.dp))
        card.groups.isEmpty() -> EndOfServiceLine()
        else -> {
            card.groups.take(STOP_CARD_MAX_ROWS).forEach { group -> GroupRow(group, card, now, withBadge = true) }
            val hidden = card.groups.size - STOP_CARD_MAX_ROWS
            if (hidden > 0) {
                Text(
                    text = otherDirectionsText(hidden),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun GroupRow(group: DepartureGroup, card: FavoriteCardUiState, now: Instant, withBadge: Boolean) {
    DirectionDepartureRow(
        badge = if (withBadge) {
            BadgeSpec(
                shortName = group.lineNumber,
                colorHex = group.lineColor,
                textColorHex = group.lineTextColor,
                mode = group.transportMode,
                hasDisruption = group.lineId in card.disruptedLineIds,
            )
        } else {
            null
        },
        title = "vers ${group.direction.name}",
        summary = summarizeDepartures(group.departures, now, directionName = group.direction.name),
        spokenLine = group.lineNumber,
        spokenDirection = group.direction.name,
    )
}

/** The favourite's own line badge (line favourites only), with the amber dot of a notice. */
@Composable
private fun FavoriteLineBadge(card: FavoriteCardUiState) {
    val favorite = card.favorite
    val shortName = favorite.lineShortName ?: return
    val color = favorite.lineColor ?: return
    val textColor = favorite.lineTextColor ?: return
    LineBadgeWithAlert(
        shortName = shortName,
        backgroundColorHex = color,
        textColorHex = textColor,
        mode = card.lineMode ?: TransportMode.BUS,
        hasDisruption = favorite.lineId in card.disruptedLineIds,
        size = LineBadgeSize.Medium,
    )
}

@Composable
private fun StopNameText(name: String, modifier: Modifier = Modifier) {
    Text(
        text = name,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun UnavailableText(modifier: Modifier = Modifier) {
    Text(
        text = "Départs indisponibles",
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun EndOfServiceLine() {
    Text(
        text = END_OF_SERVICE_LABEL,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/**
 * A favourite in Accueil's edit mode: a 56 dp row with up / down (disabled at the ends), the badge,
 * the stop name over its scope ([favoriteScopeText]), an edit button (the stop sheet on that
 * favourite's editor) and a delete button (immediate, with an undo snackbar).
 */
@Composable
fun FavoriteEditRow(
    favorite: Favorite,
    lineMode: TransportMode?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp),
        ) {
            IconButton(
                onClick = { onEvent(HomeEvent.MoveFavoriteUp(favorite.id)) },
                enabled = canMoveUp,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Monter ${favorite.stopName}")
            }
            IconButton(
                onClick = { onEvent(HomeEvent.MoveFavoriteDown(favorite.id)) },
                enabled = canMoveDown,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Descendre ${favorite.stopName}")
            }
            val shortName = favorite.lineShortName
            val color = favorite.lineColor
            val textColor = favorite.lineTextColor
            if (shortName != null && color != null && textColor != null) {
                Spacer(Modifier.width(4.dp))
                LineBadgeWithAlert(
                    shortName = shortName,
                    backgroundColorHex = color,
                    textColorHex = textColor,
                    mode = lineMode ?: TransportMode.BUS,
                    hasDisruption = false,
                    size = LineBadgeSize.Small,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = favorite.stopName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = favoriteScopeText(favorite),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { onEvent(HomeEvent.EditFavoriteClicked(favorite.id)) }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Filled.Edit, contentDescription = "Modifier ${favorite.stopName}")
            }
            IconButton(onClick = { onEvent(HomeEvent.DeleteFavoriteClicked(favorite.id)) }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Supprimer ${favorite.stopName}")
            }
        }
    }
}

/**
 * TalkBack label, e.g. *"Commerce, ligne C2 direction Gare Sud, prochain départ dans 3 minutes"*.
 * Pure but for [now].
 */
internal fun accessibleCardDescription(card: FavoriteCardUiState, now: Instant = Clock.System.now()): String {
    val favorite = card.favorite
    val base = buildString {
        append(favorite.stopName)
        favorite.lineShortName?.let { append(", ligne $it") }
        (favorite.directionName ?: favorite.direction)?.let { append(" direction $it") }
    }
    val next = card.groups
        .mapNotNull { group -> summarizeDepartures(group.departures, now).next }
        .minByOrNull { it.minutes }
    val status = when {
        card.isError -> "départs indisponibles"
        next == null -> END_OF_SERVICE_LABEL.lowercase()
        else -> {
            val unit = if (next.minutes > 1) "minutes" else "minute"
            "prochain départ dans ${next.minutes} $unit"
        }
    }
    val disruption = card.disruptions.firstOrNull()?.let { ", perturbation : ${it.title}" }.orEmpty()
    return "$base, $status$disruption"
}
