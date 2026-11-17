package com.bustramnantes.app.presentation.common.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Top corners of every sheet. */
val SheetShape: Shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)

private val HANDLE_TOP = 8.dp
private val HANDLE_BOTTOM = 14.dp
private val HANDLE_THICKNESS = 4.dp

/** Height the [SheetHandle] takes, padding included: what a sheet's peek must count for it. */
val SHEET_HANDLE_HEIGHT = HANDLE_TOP + HANDLE_THICKNESS + HANDLE_BOTTOM

/**
 * The drag handle of every sheet (modal and `BottomSheetScaffold`): a 36 x 4 dp bar in `outline`,
 * 8 dp above it and 14 dp below, then the content - instead of Material's default handle, whose
 * 22 dp of padding on each side plus the content's own top padding left a ~56 dp empty band.
 */
@Composable
fun SheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = HANDLE_TOP, bottom = HANDLE_BOTTOM),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = HANDLE_THICKNESS)
                .background(MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp)),
        )
    }
}

/**
 * The app's modal sheet, for everything that picks or shows content (filters, favourites, share,
 * a disruption notice): always fully open (no half state), the card colour, [SheetHandle], an
 * optional [title] (22 sp bold, 16 dp gutter) and the [content] above the navigation bar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppModalBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = SheetShape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 0.dp,
        dragHandle = { SheetHandle() },
        modifier = modifier,
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp)
                        .semantics { heading() },
                )
            }
            content()
        }
    }
}
