package nl.nanartravel.app.ui.components

import nl.nanartravel.app.ui.glass.frostedGlass
import nl.nanartravel.app.ui.motion.NanarSprings
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.compose.animation.core.animate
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import java.util.WeakHashMap
import kotlinx.coroutines.launch
import nl.nanartravel.app.ui.theme.Nanar
import nl.nanartravel.app.ui.theme.oneUiSheetMorphEntrance

internal val SheetMargin = 8.dp
private val BehindBlurRadius = 28.dp
private val SheetBlurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * Inside an [OneUiBottomSheet]: slides the sheet away and then dismisses it. Use it for buttons in the
 * sheet, because removing a sheet from composition directly makes it vanish without any motion.
 */
val LocalOneUiSheetDismiss = staticCompositionLocalOf<() -> Unit> { {} }

/**
 * Bottom sheet in the style of One UI's floating panels: detached from the screen edges, with a frosted
 * container and everything behind it blurred.
 *
 * The sheet is its own dialog window, so it cannot sample the screen like [frostedGlass] does. Instead the screen
 * behind it is blurred as a whole ([HostViewBlur]) and the sheet's container is slightly see-through. The window's
 * own `FLAG_BLUR_BEHIND` is not used: it can leave a stale dim layer behind when sheets follow each other quickly.
 *
 * As soon as closing starts the dialog window stops taking touches, so a tap during the slide away reaches the
 * screen under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneUiBottomSheet(
    onDismissRequest: () -> Unit,
    skipPartiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Nanar.colors
    val hostView = LocalView.current
    // Not in battery saver or with "Minder effecten" on: the sheet is then simply solid.
    val blurEnabled = SheetBlurSupported && !LocalInspectionMode.current &&
        !LocalNanarPowerState.current.isLowPowerEffective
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

    if (blurEnabled) {
        HostViewBlur(hostView = hostView, visible = !closingNow, radius = BehindBlurRadius)
    }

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
        containerColor = if (blurEnabled) c.sheetGlass else c.sheetSolid,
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
internal fun SheetDragHandle() {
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

private val ActiveHostBlurs = WeakHashMap<View, MutableMap<Any, Float>>()

private fun updateHostViewBlur(view: View, token: Any, radiusPx: Float) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val map = ActiveHostBlurs.getOrPut(view) { mutableMapOf() }
    if (radiusPx >= 0.5f) {
        map[token] = radiusPx
    } else {
        map.remove(token)
    }
    val maxRadius = map.values.maxOrNull() ?: 0f
    if (maxRadius >= 0.5f) {
        view.setRenderEffect(
            RenderEffect.createBlurEffect(maxRadius, maxRadius, Shader.TileMode.CLAMP),
        )
    } else {
        view.setRenderEffect(null)
    }
}

/** Blurs the underlying [hostView] behind the current sheet dialog window. */
@Composable
private fun HostViewBlur(hostView: View, visible: Boolean, radius: Dp) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val token = remember { Any() }
    val radiusPx = with(LocalDensity.current) { radius.toPx() }

    DisposableEffect(hostView, token) {
        onDispose {
            updateHostViewBlur(hostView, token, 0f)
        }
    }
    LaunchedEffect(hostView, token, visible, radiusPx) {
        val current = ActiveHostBlurs[hostView]?.get(token) ?: 0f
        val target = if (visible) radiusPx else 0f
        animate(
            initialValue = current,
            targetValue = target,
            animationSpec = NanarSprings.calm(),
        ) { value, _ ->
            updateHostViewBlur(hostView, token, value)
        }
    }
}
