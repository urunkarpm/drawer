package com.urunkarpm.drawer.feature.todo.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.urunkarpm.drawer.core.common.util.TodoUtils
import com.urunkarpm.drawer.core.designsystem.animation.FluidSpringPhysics
import com.urunkarpm.drawer.core.designsystem.animation.rememberMotionEnabled
import com.urunkarpm.drawer.core.designsystem.component.LocalMonochromeIcons
import com.urunkarpm.drawer.core.designsystem.haptics.LocalCrispHaptics
import com.urunkarpm.drawer.core.model.TodoItem
import com.urunkarpm.drawer.core.model.TodoPriority
import com.urunkarpm.drawer.core.model.TodoStatus

@Composable
fun TodoItemRow(
    task: TodoItem,
    isStale: Boolean,
    isNearbyNow: Boolean,
    onComplete: (TodoItem) -> Unit,
    onDelete: ((TodoItem) -> Unit)? = null,
    onCyclePriority: ((TodoItem) -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    onDragStart: (() -> Unit)? = null,
    onDrag: ((Float) -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val crispHaptics = LocalCrispHaptics.current
    val isMonochrome = LocalMonochromeIcons.current
    val now = System.currentTimeMillis()
    val isOverdue = TodoUtils.isOverdue(task.deadlineUtc, now)
    val cardInteraction = remember { MutableInteractionSource() }
    var showMenu by remember { mutableStateOf(false) }

    val priorityColor = rememberAnimatedPriorityColor(task.priority, isMonochrome)
    val (isCompleting, triggerComplete) = rememberCompletionSequence(task.id) {
        onComplete(task)
    }

    val formattedDeadline = remember(task.deadlineUtc, task.deadlineZoneId) {
        val utc = task.deadlineUtc ?: return@remember null
        if (utc <= 0L) return@remember null
        TodoUtils.formatDeadline(utc, task.deadlineZoneId)
    }

    val targetContainerColor = when {
        isDragging -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f)
        isNearbyNow -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
        isStale || isOverdue -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.20f)
        task.priority == TodoPriority.HIGH && task.status == TodoStatus.OPEN -> {
            if (isMonochrome) MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.70f)
            else Color(0xFFEF5350).copy(alpha = 0.08f)
        }
        else -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.70f)
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = FluidSpringPhysics.fluidSpring(),
        label = "rowContainerColor"
    )

    val targetBorderColor = when {
        isDragging -> MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
        isNearbyNow -> MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
        isStale || isOverdue -> MaterialTheme.colorScheme.error.copy(alpha = 0.40f)
        task.status == TodoStatus.DONE -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f)
        task.priority == TodoPriority.HIGH -> priorityColor.copy(alpha = 0.45f)
        else -> priorityColor.copy(alpha = 0.28f)
    }
    val borderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = FluidSpringPhysics.fluidSpring(),
        label = "rowBorderColor"
    )

    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.03f else 1f,
        animationSpec = FluidSpringPhysics.fluidSpring(dampingRatio = 0.72f, stiffness = 500f),
        label = "rowDragScale"
    )
    val dragElevation by animateDpAsState(
        targetValue = if (isDragging) 10.dp else 0.dp,
        animationSpec = FluidSpringPhysics.fluidSpring(),
        label = "rowDragElevation"
    )
    val completingAlpha by animateFloatAsState(
        targetValue = if (isCompleting) 0.55f else 1f,
        animationSpec = FluidSpringPhysics.criticallyDampedSpring(),
        label = "rowCompletingAlpha"
    )

    val dragModifier = if (onDragStart != null && onDrag != null && onDragEnd != null) {
        Modifier.pointerInput(task.id) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    crispHaptics.confirm()
                    onDragStart()
                },
                onDrag = { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.y)
                },
                onDragEnd = { onDragEnd() },
                onDragCancel = { onDragEnd() }
            )
        }
    } else {
        Modifier
    }

    Card(
        onClick = {
            crispHaptics.click()
            onClick?.invoke()
        },
        interactionSource = cardInteraction,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isDragging) 1.5.dp else 1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = dragElevation),
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                translationY = if (isDragging) dragOffsetY else 0f
                scaleX = dragScale
                scaleY = dragScale
            }
            .then(dragModifier)
            .elasticPressScale(cardInteraction)
            .alpha(completingAlpha)
            .padding(horizontal = 4.dp, vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Priority Accent Stripe
            if (task.status == TodoStatus.OPEN) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(priorityColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }

            // Animated Ring-to-Check Completion Control
            TodoCompletionCheckbox(
                isDone = task.status == TodoStatus.DONE,
                isCompleting = isCompleting,
                priorityColor = priorityColor,
                isMonochrome = isMonochrome,
                onToggle = triggerComplete
            )

            Spacer(modifier = Modifier.width(6.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Title + Badges
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val isDone = task.status == TodoStatus.DONE
                    val strike = isDone || isCompleting
                    val motionEnabled = rememberMotionEnabled()
                    val strikeProgress = remember(task.id) { Animatable(if (isDone) 1f else 0f) }
                    LaunchedEffect(isCompleting, isDone, motionEnabled) {
                        val target = if (strike) 1f else 0f
                        if (!motionEnabled || isDone) {
                            strikeProgress.snapTo(target)
                        } else if (isCompleting) {
                            strikeProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                            )
                        } else {
                            strikeProgress.snapTo(0f)
                        }
                    }
                    val strikeColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = when (task.priority) {
                                TodoPriority.HIGH -> FontWeight.Bold
                                TodoPriority.NORMAL -> FontWeight.SemiBold
                                TodoPriority.LOW -> FontWeight.Medium
                            },
                            textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = when {
                            strike -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            isOverdue -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .drawWithContent {
                                drawContent()
                                val p = strikeProgress.value
                                if (!isDone && p > 0.001f) {
                                    val y = size.height * 0.54f
                                    drawLine(
                                        color = strikeColor,
                                        start = Offset(0f, y),
                                        end = Offset(size.width * p.coerceIn(0f, 1f), y),
                                        strokeWidth = 1.6.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                    )

                    if (isStale && task.status == TodoStatus.OPEN) {
                        Surface(
                            color = MaterialTheme.colorScheme.error,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Stale",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onError,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (isNearbyNow && task.status == TodoStatus.OPEN) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Nearby",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Interactive Priority Pill
                    if (task.status == TodoStatus.OPEN) {
                        val pillInteraction = remember { MutableInteractionSource() }
                        Surface(
                            onClick = {
                                crispHaptics.tick()
                                onCyclePriority?.invoke(task)
                            },
                            interactionSource = pillInteraction,
                            color = priorityColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, priorityColor.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.elasticPressScale(pillInteraction, pressedScale = 0.90f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(priorityColor)
                                )
                                Text(
                                    text = when (task.priority) {
                                        TodoPriority.HIGH -> "High"
                                        TodoPriority.NORMAL -> "Normal"
                                        TodoPriority.LOW -> "Low"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = priorityColor
                                )
                            }
                        }
                    }
                }

                // Note if present
                val note = task.note
                if (!note.isNullOrBlank()) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Place name and Deadline Row
                val placeName = task.placeName
                if (!placeName.isNullOrBlank() || formattedDeadline != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!placeName.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = if (isNearbyNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = placeName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isNearbyNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        if (formattedDeadline != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    tint = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = formattedDeadline,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isOverdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                }
            }

            // Subtle drag indicator + contextual actions menu
            if (onDragStart != null || onMoveUp != null || onMoveDown != null || onDelete != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onDragStart != null) {
                        Icon(
                            imageVector = Icons.Default.DragHandle,
                            contentDescription = "Long press to reorder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                alpha = if (isDragging) 0.9f else 0.35f
                            ),
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .size(16.dp)
                        )
                    }

                    if (onMoveUp != null || onMoveDown != null || onDelete != null) {
                        Box {
                            IconButton(
                                onClick = {
                                    crispHaptics.tick()
                                    showMenu = true
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = "Task actions",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                                if (onMoveUp != null) {
                                    DropdownMenuItem(
                                        text = { Text("Move up") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowUp,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            crispHaptics.tick()
                                            onMoveUp()
                                        }
                                    )
                                }
                                if (onMoveDown != null) {
                                    DropdownMenuItem(
                                        text = { Text("Move down") },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = null
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            crispHaptics.tick()
                                            onMoveDown()
                                        }
                                    )
                                }
                                if (onDelete != null) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Delete",
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.DeleteOutline,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showMenu = false
                                            crispHaptics.confirm()
                                            onDelete(task)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
