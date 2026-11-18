package com.bustramnantes.app.presentation.common.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bustramnantes.app.domain.model.Departure
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.common.theme.tabular
import com.bustramnantes.app.presentation.common.utils.DepartureSummary
import com.bustramnantes.app.presentation.common.utils.END_OF_SERVICE_LABEL
import com.bustramnantes.app.presentation.common.utils.PHANTOM_DEPARTURE_LABEL
import com.bustramnantes.app.presentation.common.utils.describeDepartureSummary
import com.bustramnantes.app.presentation.common.utils.destinationLabel

/** Size of a [NextDepartureBlock]: 26 sp minutes (one-direction favourite) or 18 sp (rows). */
enum class NextDepartureSize { Large, Medium }

/**
 * A line badge as loose fields (a departure's or a favourite's), for [DirectionDepartureRow].
 * [colorHex] / [textColorHex] with or without a leading `#`.
 */
data class BadgeSpec(
    val shortName: String,
    val colorHex: String,
    val textColorHex: String,
    val mode: TransportMode,
    val hasDisruption: Boolean = false,
)

/**
 * The time block on the right of a departure row, right-aligned, from a [DepartureSummary]:
 *
 * - the suspected phantoms scheduled before the next departure, each as a small struck-through
 *   "17:43 · probablement supprimé" line (outline colour, italic) above the time;
 * - real time: [LiveDot], the minutes large and bold in `primary` ("5"), then "min" in 13 sp;
 * - theoretical: "17:43 · théorique" in 15 sp, `onSurfaceVariant` - the dot, the weight and the word
 *   carry the difference, not colour and motion alone;
 * - under it, [DepartureSummary.followingText] ("puis 16, 27 min") in 13 sp;
 * - no departure: [END_OF_SERVICE_LABEL] in 13 sp.
 *
 * All figures are tabular. TalkBack reads the whole row ([DirectionDepartureRow]), not this block.
 */
@Composable
fun NextDepartureBlock(
    summary: DepartureSummary,
    modifier: Modifier = Modifier,
    size: NextDepartureSize = NextDepartureSize.Medium,
) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier = modifier, horizontalAlignment = Alignment.End) {
        summary.phantomsBefore.forEach { time ->
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(time) }
                    append(" · $PHANTOM_DEPARTURE_LABEL")
                },
                style = MaterialTheme.typography.bodySmall.tabular(),
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
            )
        }
        val next = summary.next
        when {
            next == null -> Text(
                text = END_OF_SERVICE_LABEL,
                style = MaterialTheme.typography.bodySmall,
                color = variant,
            )
            next.isRealtime -> Row(verticalAlignment = Alignment.CenterVertically) {
                LiveDot()
                Spacer(Modifier.width(6.dp))
                Text(
                    text = next.text,
                    style = MaterialTheme.typography.bodyLarge.tabular(),
                    fontSize = if (size == NextDepartureSize.Large) 26.sp else 18.sp,
                    lineHeight = if (size == NextDepartureSize.Large) 30.sp else 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                next.unit?.let { unit ->
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            else -> Text(
                text = "${next.clock} · théorique",
                style = MaterialTheme.typography.bodyLarge.tabular(),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = variant,
                maxLines = 1,
            )
        }
        summary.followingText?.let { following ->
            Text(
                text = following,
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = variant,
                maxLines = 1,
            )
        }
    }
}

/**
 * One row per line + direction, the same wherever departures are listed (stop sheet, favourite
 * cards with several directions, journey legs): an optional 30 dp [badge], the [title] (the
 * direction, "vers Gare Sud", 15 sp / 500, one line) over an optional [subtitle], and the
 * [NextDepartureBlock] on the right. A short run ([DepartureSummary.nextShortRun]) adds a
 * "→ Espace Diderot" line, the arrow an icon. At least 58 dp high.
 *
 * TalkBack reads the row as one sentence ([describeDepartureSummary]): "Ligne C1 vers Gare de
 * Chantenay, prochain départ dans 5 minutes, temps réel, puis 16 et 27 minutes". [trailing] (an
 * expand chevron, a button) stays its own node.
 *
 * @param spokenLine / [spokenDirection] what the sentence names; defaults: the badge's line and the
 *   title.
 */
@Composable
fun DirectionDepartureRow(
    badge: BadgeSpec?,
    title: String,
    summary: DepartureSummary,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    blockSize: NextDepartureSize = NextDepartureSize.Medium,
    spokenLine: String? = badge?.shortName,
    spokenDirection: String? = title,
    trailing: (@Composable () -> Unit)? = null,
) {
    val description = describeDepartureSummary(summary, spokenLine, spokenDirection)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .clearAndSetSemantics { },
        ) {
            if (badge != null) {
                LineBadgeWithAlert(
                    shortName = badge.shortName,
                    backgroundColorHex = badge.colorHex,
                    textColorHex = badge.textColorHex,
                    mode = badge.mode,
                    hasDisruption = badge.hasDisruption,
                    size = LineBadgeSize.Medium,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                subtitle?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                summary.nextShortRun?.let { ShortRunLabel(it) }
            }
            NextDepartureBlock(summary = summary, size = blockSize)
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            trailing()
        }
    }
}

/** "→ Espace Diderot" for a short run, the arrow a Material icon (no glyph in UI text). */
@Composable
fun ShortRunLabel(destination: String, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = destination,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The former one-line-per-departure row: optional badge, [DepartureTimeText] ("3 min (17:43)"),
 * then the "→ …" label from [destinationLabel]. Kept only until the stop sheet (WP-08) and the
 * favourite cards (WP-03) use [DirectionDepartureRow]; deleted afterwards (WP-11).
 */
@Deprecated("One row per line and direction now: use DirectionDepartureRow with summarizeDepartures.")
@Composable
fun DepartureRow(
    departure: Departure,
    fixedDirectionName: String?,
    modifier: Modifier = Modifier,
    showLineBadge: Boolean = false,
    hasDisruption: Boolean = false,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (showLineBadge) {
            LineBadgeWithAlert(
                shortName = departure.lineNumber,
                backgroundColorHex = departure.lineColor,
                textColorHex = departure.lineTextColor,
                mode = departure.transportMode,
                hasDisruption = hasDisruption,
                size = LineBadgeSize.Small,
            )
            Spacer(Modifier.width(8.dp))
        }
        DepartureTimeText(departure = departure)
        departure.destinationLabel(fixedDirectionName)?.let { destination ->
            Spacer(Modifier.width(8.dp))
            ShortRunLabel(destination, modifier = Modifier.weight(1f))
        }
    }
}
