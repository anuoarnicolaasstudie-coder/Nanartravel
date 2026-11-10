package nl.nanartravel.app.ui.components

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.oneUiSheetMorphEntrance

private val SheetMargin = 8.dp

/**
 * Inside an [OneUiBottomSheet]: slides the sheet away and then dismisses it. Use it for buttons in the
 * sheet, because removing a sheet from composition directly makes it vanish without any motion.
 */
val LocalOneUiSheetDismiss = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Bottom sheet in the style of One UI's floating panels: detached from the screen edges.
 *
 * Uses zero-shader RenderThread scrim/scale instead of per-frame RenderEffect blur reallocation, and immediately
 * marks the dialog window `FLAG_NOT_TOUCHABLE` as soon as dismissal starts so touches pass straight through to the
 * underlying screen during the closing slide animation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneUiBottomSheet(
    onDismissRequest: () -> Unit,
    skipPartiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Nanar.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    var isClosing by remember { mutableStateOf(false) }
    val animatedDismiss: () -> Unit = remember(sheetState, scope) {
        {
            isClosing = true
            scope.launch { sheetState.hide() }.invokeOnCompletion { currentOnDismiss() }
        }
    }

    var hasShown by remember { mutableStateOf(false) }
    if (sheetState.targetValue != SheetValue.Hidden || sheetState.currentValue != SheetValue.Hidden) {
        hasShown = true
    }
    val closingNow = isClosing || (hasShown && sheetState.targetValue == SheetValue.Hidden)

    ModalBottomSheet(
        onDismissRequest = {
            isClosing = true
            onDismissRequest()
        },
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
            // The IME padding is already applied around the sheet.
            .windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime))
            .padding(start = SheetMargin, end = SheetMargin, bottom = SheetMargin),
        sheetState = sheetState,
        shape = SheetShape,
        containerColor = c.sheetSolid,
        contentColor = c.textPrimary,
        scrimColor = if (closingNow) Color.Transparent else c.scrim,
        dragHandle = { SheetDragHandle() },
        contentWindowInsets = { WindowInsets(0) },
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow, closingNow) {
            if (closingNow) {
                dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            } else {
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            }
        }
        CompositionLocalProvider(LocalOneUiSheetDismiss provides animatedDismiss) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .oneUiSheetMorphEntrance(),
                content = content,
            )
        }
    }
}

@Composable
private fun SheetDragHandle() {
    val c = Nanar.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 4.dp)
                .background(c.textTertiary.copy(alpha = 0.55f), PillShape),
        )
    }
}
