package com.urunkarpm.drawer.feature.todo.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.urunkarpm.drawer.core.designsystem.animation.FluidSpringPhysics
import com.urunkarpm.drawer.core.designsystem.haptics.LocalCrispHaptics
import com.urunkarpm.drawer.core.model.TodoPriority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Shared priority color resolver supporting Monochrome Vibe mode and animated transitions.
 */
@Composable
fun rememberAnimatedPriorityColor(
    priority: TodoPriority,
    isMonochrome: Boolean
): Color {
    val targetColor = if (isMonochrome) {
        when (priority) {
            TodoPriority.HIGH -> MaterialTheme.colorScheme.onSurface
            TodoPriority.NORMAL -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            TodoPriority.LOW -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        }
    } else {
        when (priority) {
            TodoPriority.HIGH -> Color(0xFFEF5350)   // Red
            TodoPriority.NORMAL -> Color(0xFF4CAF50) // Green
            TodoPriority.LOW -> Color(0xFF29B6F6)    // Blue
        }
    }
    val animatedColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = FluidSpringPhysics.fluidSpring(),
        label = "priorityColor"
    )
    return animatedColor
}

/**
 * Applies a tactile spring press-squish effect when the given [interactionSource] is pressed.
 */
fun Modifier.elasticPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = FluidSpringPhysics.fluidSpring(
            dampingRatio = 0.65f,
            stiffness = 520f
        ),
        label = "elasticPressScale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Animated ring-to-check completion control.
 * Open tasks render as an unfilled priority-tinted ring; tapping pops a filled check
 * with spring physics before invoking [onComplete].
 */
@Composable
fun TodoCompletionCheckbox(
    isDone: Boolean,
    isCompleting: Boolean,
    priorityColor: Color,
    isMonochrome: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val crispHaptics = LocalCrispHaptics.current
    val interactionSource = remember { MutableInteractionSource() }
    val showChecked = isDone || isCompleting

    val checkedFillColor = if (isMonochrome) {
        MaterialTheme.colorScheme.primary
    } else {
        Color(0xFF4CAF50)
    }

    val ringColor by animateColorAsState(
        targetValue = if (showChecked) checkedFillColor else priorityColor.copy(alpha = 0.85f),
        animationSpec = FluidSpringPhysics.fluidSpring(),
        label = "checkboxRingColor"
    )
    val fillColor by animateColorAsState(
        targetValue = if (showChecked) checkedFillColor else Color.Transparent,
        animationSpec = FluidSpringPhysics.fluidSpring(),
        label = "checkboxFillColor"
    )
    val popScale by animateFloatAsState(
        targetValue = if (isCompleting) 1.16f else 1f,
        animationSpec = FluidSpringPhysics.fluidSpring(
            dampingRatio = 0.55f,
            stiffness = 550f
        ),
        label = "checkboxPopScale"
    )
    val checkAlpha by animateFloatAsState(
        targetValue = if (showChecked) 1f else 0f,
        animationSpec = FluidSpringPhysics.criticallyDampedSpring(),
        label = "checkboxCheckAlpha"
    )

    Box(
        modifier = modifier
            .size(36.dp)
            .elasticPressScale(interactionSource, pressedScale = 0.88f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isCompleting,
                role = Role.Checkbox,
                onClick = {
                    crispHaptics.confirm()
                    onToggle()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                },
            shape = CircleShape,
            color = fillColor,
            border = BorderStroke(2.dp, ringColor)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (checkAlpha > 0.01f) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = if (isDone) "Completed" else "Complete task",
                        tint = if (isMonochrome) MaterialTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier
                            .size(14.dp)
                            .alpha(checkAlpha)
                    )
                }
            }
        }
    }
}

/**
 * Coordinates a 200ms celebratory completion sequence so the user sees the ring pop &
 * strikethrough before the item animates out of the LazyColumn.
 */
@Composable
fun rememberCompletionSequence(
    taskId: Long,
    onComplete: () -> Unit
): Pair<Boolean, () -> Unit> {
    var isCompleting by remember(taskId) { mutableStateOf(false) }
    val latestOnComplete by rememberUpdatedState(onComplete)

    LaunchedEffect(isCompleting) {
        if (isCompleting) {
            delay(200L)
            latestOnComplete()
        }
    }

    return isCompleting to {
        if (!isCompleting) {
            isCompleting = true
        }
    }
}

/**
 * Vertical drag-and-drop state for LazyColumn task items.
 * Operates exclusively on vertical drag after long-press so it never conflicts
 * with Drawer's horizontal pager.
 */
class TodoDragDropState(
    private val listState: LazyListState,
    private val scope: CoroutineScope,
    private val canSwap: (fromId: Long, toId: Long) -> Boolean,
    private val onMove: (fromId: Long, toId: Long) -> Unit,
    private val onSwapHaptic: () -> Unit
) {
    var draggingItemId by mutableStateOf<Long?>(null)
        private set

    private val _dragOffsetY = Animatable(0f)
    val dragOffsetY: Float
        get() = _dragOffsetY.value

    private var currentDragRawOffset by mutableFloatStateOf(0f)

    fun onDragStart(itemId: Long) {
        draggingItemId = itemId
        currentDragRawOffset = 0f
        scope.launch {
            _dragOffsetY.snapTo(0f)
        }
    }

    fun onDrag(deltaY: Float) {
        val activeId = draggingItemId ?: return
        currentDragRawOffset += deltaY
        scope.launch {
            _dragOffsetY.snapTo(currentDragRawOffset)
        }

        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val currentItemInfo = visibleItems.firstOrNull { it.key == activeId } ?: return

        val draggedCenter = currentItemInfo.offset + currentItemInfo.size / 2f + currentDragRawOffset
        val targetItem = visibleItems.firstOrNull { item ->
            val keyLong = item.key as? Long ?: return@firstOrNull false
            keyLong != activeId && canSwap(activeId, keyLong) && isWithinItemBounds(draggedCenter, item)
        }

        if (targetItem != null) {
            val targetId = targetItem.key as? Long ?: return
            val offsetDelta = currentItemInfo.offset - targetItem.offset
            currentDragRawOffset += offsetDelta
            scope.launch {
                _dragOffsetY.snapTo(currentDragRawOffset)
            }
            onSwapHaptic()
            onMove(activeId, targetId)
        }
    }

    fun onDragEnd() {
        if (draggingItemId == null) return
        scope.launch {
            _dragOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = FluidSpringPhysics.fluidSpring()
            )
            draggingItemId = null
            currentDragRawOffset = 0f
        }
    }

    private fun isWithinItemBounds(y: Float, item: LazyListItemInfo): Boolean {
        val top = item.offset.toFloat()
        val bottom = (item.offset + item.size).toFloat()
        return y in top..bottom
    }
}

@Composable
fun rememberTodoDragDropState(
    listState: LazyListState,
    canSwap: (fromId: Long, toId: Long) -> Boolean = { _, _ -> true },
    onMove: (fromId: Long, toId: Long) -> Unit
): TodoDragDropState {
    val scope = rememberCoroutineScope()
    val crispHaptics = LocalCrispHaptics.current
    val latestCanSwap by rememberUpdatedState(canSwap)
    val latestOnMove by rememberUpdatedState(onMove)
    return remember(listState) {
        TodoDragDropState(
            listState = listState,
            scope = scope,
            canSwap = { fromId, toId -> latestCanSwap(fromId, toId) },
            onMove = { fromId, toId -> latestOnMove(fromId, toId) },
            onSwapHaptic = { crispHaptics.tick() }
        )
    }
}

/**
 * Elastic rubber-band pull-down-to-add container wrapping a scrollable list.
 * Only intercepts downward pulls when the list is already at scroll position 0.
 */
@Composable
fun PullToQuickAddContainer(
    listState: LazyListState,
    enabled: Boolean,
    onTriggerAdd: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (pullOffsetPx: Float) -> Unit
) {
    val density = LocalDensity.current
    val crispHaptics = LocalCrispHaptics.current
    val scope = rememberCoroutineScope()
    val latestOnTriggerAdd by rememberUpdatedState(onTriggerAdd)
    val thresholdPx = with(density) { 80.dp.toPx() }
    val rubberCoeff = with(density) { 180.dp.toPx() }

    val pullAnimatable = remember { Animatable(0f) }
    var rawPull by remember { mutableFloatStateOf(0f) }
    var crossedThreshold by remember { mutableStateOf(false) }

    val visibleDisplacement = FluidSpringPhysics.rubberBand(pullAnimatable.value, rubberCoeff)
    val progress = (visibleDisplacement / thresholdPx).coerceIn(0f, 1f)

    val nestedScrollConnection = remember(enabled, listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!enabled || source != NestedScrollSource.UserInput) return Offset.Zero
                // If user is pushing back up while pull header is open, consume it first
                if (rawPull > 0f && available.y < 0f) {
                    val consumedY = available.y.coerceAtLeast(-rawPull)
                    rawPull = (rawPull + consumedY).coerceAtLeast(0f)
                    scope.launch { pullAnimatable.snapTo(rawPull) }
                    val nowCrossed = FluidSpringPhysics.rubberBand(rawPull, rubberCoeff) >= thresholdPx
                    crossedThreshold = nowCrossed
                    return Offset(0f, consumedY)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!enabled || source != NestedScrollSource.UserInput) return Offset.Zero
                val atTop = listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0
                if (atTop && available.y > 0f) {
                    rawPull += available.y
                    scope.launch { pullAnimatable.snapTo(rawPull) }
                    val displaced = FluidSpringPhysics.rubberBand(rawPull, rubberCoeff)
                    val nowCrossed = displaced >= thresholdPx
                    if (nowCrossed && !crossedThreshold) {
                        crispHaptics.tick()
                    }
                    crossedThreshold = nowCrossed
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawPull > 0f) {
                    val shouldTrigger = crossedThreshold
                    rawPull = 0f
                    crossedThreshold = false
                    if (shouldTrigger) {
                        crispHaptics.confirm()
                        latestOnTriggerAdd()
                    }
                    pullAnimatable.animateTo(
                        targetValue = 0f,
                        animationSpec = FluidSpringPhysics.fluidSpring()
                    )
                }
                return Velocity.Zero
            }
        }
    }

    Box(
        modifier = modifier.nestedScroll(nestedScrollConnection)
    ) {
        if (visibleDisplacement > 2f) {
            val pillHeight = with(density) { visibleDisplacement.toDp().coerceAtMost(56.dp) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pillHeight)
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                val pillColor by animateColorAsState(
                    targetValue = if (crossedThreshold) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)
                    },
                    animationSpec = FluidSpringPhysics.fluidSpring(),
                    label = "pullPillColor"
                )
                Surface(
                    color = pillColor,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (crossedThreshold) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                        }
                    ),
                    modifier = Modifier.graphicsLayer {
                        alpha = progress.coerceIn(0.2f, 1f)
                        val s = 0.88f + 0.12f * progress
                        scaleX = s
                        scaleY = s
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = if (crossedThreshold) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .size(16.dp)
                                .graphicsLayer {
                                    rotationZ = progress * 90f
                                }
                        )
                        Text(
                            text = if (crossedThreshold) "Release to add task" else "Pull to add task",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (crossedThreshold) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier.offset {
                IntOffset(0, visibleDisplacement.roundToInt())
            }
        ) {
            content(visibleDisplacement)
        }
    }
}
