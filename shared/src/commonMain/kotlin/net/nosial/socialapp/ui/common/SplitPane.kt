package net.nosial.socialapp.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import net.nosial.socialapp.platform.PlatformEnv
import net.nosial.socialapp.theme.LocalAppUiSettings
import net.nosial.socialapp.theme.MAX_MASTER_PANE_WIDTH_DP
import net.nosial.socialapp.theme.MIN_MASTER_PANE_WIDTH_DP
import net.nosial.socialapp.theme.SocialColors

/**
 * Shared two-pane desktop split layout whose divider can be dragged horizontally
 * to resize the master pane consistently across all five tabs. Double-click the
 * divider to reset to the default 360 dp width. When not [wide], only one pane is
 * shown; both layouts share one tree, so a pane keeps its state when the width changes.
 */
@Composable
fun ResizableSplitPane(
    wide: Boolean,
    showDetail: Boolean,
    master: @Composable () -> Unit,
    detail: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiSettings = LocalAppUiSettings.current
    val density = LocalDensity.current

    DisposableEffect(wide, showDetail) {
        uiSettings.detailOpen = !wide && showDetail
        onDispose { uiSettings.detailOpen = false }
    }

    var maxMaster by remember { mutableFloatStateOf(MAX_MASTER_PANE_WIDTH_DP) }
    Row(
        modifier = modifier.fillMaxSize().onSizeChanged { size ->
            val width = with(density) { size.width.toDp().value }
            maxMaster = (width - 320f).coerceIn(MIN_MASTER_PANE_WIDTH_DP, MAX_MASTER_PANE_WIDTH_DP)
        },
    ) {
        if (wide || !showDetail) {
            val width = uiSettings.masterPaneWidthDp.coerceIn(MIN_MASTER_PANE_WIDTH_DP, maxMaster)
            Box(
                modifier = (if (wide) Modifier.width(width.dp) else Modifier.weight(1f))
                    .fillMaxHeight()
                    .testTag("split_pane_master"),
            ) {
                master()
            }
        }

        if (wide) {
            val interactionSource = remember { MutableInteractionSource() }
            val isHovered by interactionSource.collectIsHoveredAsState()
            var isDragging by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .testTag("split_pane_handle")
                    .hoverable(interactionSource)
                    .pointerHoverIcon(PlatformEnv.horizontalResizePointer())
                    .pointerInput(maxMaster) {
                        detectHorizontalDragGestures(
                            onDragStart = { isDragging = true },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val deltaDp = with(density) { dragAmount.toDp().value }
                                uiSettings.resizeMasterPane(deltaDp, maxMaster)
                            },
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = { uiSettings.resetMasterPaneWidth() },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                val active = isHovered || isDragging
                Box(
                    modifier = Modifier
                        .width(if (active) 2.dp else 1.dp)
                        .fillMaxHeight()
                        .background(
                            if (active) {
                                uiSettings.accent.copy(alpha = 0.85f)
                            } else {
                                SocialColors.Divider
                            },
                        ),
                )
                if (active) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(36.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(uiSettings.accent),
                    )
                }
            }
        }

        if (wide || showDetail) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                detail()
            }
        }
    }
}
