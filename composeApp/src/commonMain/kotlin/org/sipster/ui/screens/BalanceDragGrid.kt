package org.sipster.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.sipster.domain.BalanceGridOrder
import org.sipster.storage.currentEpochMs
import org.sipster.theme.SipSpacing

/**
 * Pure Compose 2-column reorderable grid for SIP & carrier balance cards.
 *
 * Uses long-press drag gestures, slot bounding boxes computed relative to the grid container,
 * haptic feedback, debounced swapping, and scale/elevation/alpha feedback while dragging.
 */
@Composable
fun BalanceTwoColumnDragGrid(
    keys: List<String>,
    onReorder: (List<String>) -> Unit,
    reorderMode: Boolean,
    modifier: Modifier = Modifier,
    itemContent: @Composable (key: String, isDragging: Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentKeys by rememberUpdatedState(keys)
    val currentOnReorder by rememberUpdatedState(onReorder)

    var gridCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val slotBounds = remember { mutableStateMapOf<String, Rect>() }

    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var dragPointerInGrid by remember { mutableStateOf(Offset.Zero) }
    var lastSwapMs by remember { mutableStateOf(0L) }

    // Clean stale slot bounds outside composition when keys change
    val keySet = remember(keys) { keys.toSet() }
    LaunchedEffect(keySet) {
        slotBounds.keys.toList().forEach { k ->
            if (k !in keySet) slotBounds.remove(k)
        }
    }

    val rows = remember(keys) { keys.chunked(2) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { gridCoordinates = it },
        verticalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
    ) {
        rows.forEachIndexed { rowIndex, rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SipSpacing.GutterMd),
            ) {
                rowKeys.forEachIndexed { colIndex, key ->
                    val isDragging = draggingKey == key
                    val currentIndex = rowIndex * 2 + colIndex
                    val moveActions = remember(key, keys) {
                        buildList {
                            if (currentIndex > 0) {
                                add(
                                    CustomAccessibilityAction("Move earlier") {
                                        val prevKey = currentKeys.getOrNull(currentIndex - 1) ?: return@CustomAccessibilityAction false
                                        val nextOrder = BalanceGridOrder.moveCardKey(
                                            order = currentKeys,
                                            fromKey = key,
                                            toKey = prevKey,
                                        )
                                        if (nextOrder != currentKeys) {
                                            currentOnReorder(nextOrder)
                                            true
                                        } else {
                                            false
                                        }
                                    },
                                )
                            }
                            if (currentIndex in 0 until keys.lastIndex) {
                                add(
                                    CustomAccessibilityAction("Move later") {
                                        val nextKey = currentKeys.getOrNull(currentIndex + 1) ?: return@CustomAccessibilityAction false
                                        val nextOrder = BalanceGridOrder.moveCardKey(
                                            order = currentKeys,
                                            fromKey = key,
                                            toKey = nextKey,
                                        )
                                        if (nextOrder != currentKeys) {
                                            currentOnReorder(nextOrder)
                                            true
                                        } else {
                                            false
                                        }
                                    },
                                )
                            }
                        }
                    }
                    val scale by animateFloatAsState(
                        targetValue = if (isDragging) 1.04f else 1f,
                        animationSpec = spring(stiffness = 500f, dampingRatio = 0.75f),
                        label = "cardDragScale",
                    )
                    val alpha by animateFloatAsState(
                        targetValue = when {
                            isDragging -> 0.94f
                            draggingKey != null -> 0.88f
                            else -> 1f
                        },
                        label = "cardDragAlpha",
                    )
                    val elevation by animateDpAsState(
                        targetValue = if (isDragging) 12.dp else 0.dp,
                        label = "cardDragElevation",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .zIndex(if (isDragging) 10f else 0f)
                            .semantics {
                                if (moveActions.isNotEmpty()) {
                                    customActions = moveActions
                                }
                            }
                            .onGloballyPositioned { coords ->
                                val parent = gridCoordinates
                                if (parent != null && parent.isAttached && coords.isAttached) {
                                    slotBounds[key] = parent.localBoundingBoxOf(coords, clipBounds = false)
                                }
                            }
                            .graphicsLayer {
                                translationX = if (isDragging) dragOffset.x else 0f
                                translationY = if (isDragging) dragOffset.y else 0f
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                                shadowElevation = elevation.toPx()
                            }
                            .pointerInput(key, reorderMode) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { localStart ->
                                        draggingKey = key
                                        dragOffset = Offset.Zero
                                        val bounds = slotBounds[key]
                                        dragPointerInGrid = if (bounds != null) {
                                            Offset(bounds.left + localStart.x, bounds.top + localStart.y)
                                        } else {
                                            Offset.Zero
                                        }
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffset += dragAmount
                                        dragPointerInGrid += dragAmount

                                        val now = currentEpochMs()
                                        if (now - lastSwapMs < 140L) return@detectDragGesturesAfterLongPress

                                        val targetKey = slotBounds.entries.firstOrNull { (candidateKey, rect) ->
                                            candidateKey != key && rect.contains(dragPointerInGrid)
                                        }?.key

                                        if (targetKey != null) {
                                            val activeOrder = currentKeys
                                            val nextOrder = BalanceGridOrder.moveCardKey(
                                                order = activeOrder,
                                                fromKey = key,
                                                toKey = targetKey,
                                            )
                                            if (nextOrder != activeOrder) {
                                                val fromRect = slotBounds[key]
                                                val toRect = slotBounds[targetKey]
                                                if (fromRect != null && toRect != null) {
                                                    dragOffset -= (toRect.topLeft - fromRect.topLeft)
                                                }
                                                lastSwapMs = now
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                currentOnReorder(nextOrder)
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        draggingKey = null
                                        dragOffset = Offset.Zero
                                    },
                                    onDragCancel = {
                                        draggingKey = null
                                        dragOffset = Offset.Zero
                                    },
                                )
                            },
                    ) {
                        itemContent(key, isDragging)
                    }
                }
                if (rowKeys.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
