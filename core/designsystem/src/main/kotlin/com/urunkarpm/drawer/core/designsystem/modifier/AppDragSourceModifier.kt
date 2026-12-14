package com.urunkarpm.drawer.core.designsystem.modifier

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import com.urunkarpm.drawer.core.designsystem.haptics.LocalCrispHaptics
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

/**
 * Unified gesture detector combining instantaneous tap execution, list scroll passthrough,
 * and long-press drag-to-drawer / drag-to-dock.
 */
fun Modifier.appDragSource(
    key: Any?,
    onAppClick: () -> Unit,
    onAppLongClick: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: (isDropped: Boolean) -> Unit,
    longPressRequired: Boolean = true
): Modifier = composed {
    val crispHaptics = LocalCrispHaptics.current
    val coordsHolder = remember { arrayOfNulls<LayoutCoordinates>(1) }

    // ponytail: onPlaced captures coordinates during placement without firing 30+ post-traversal callbacks on every frame during scrolling; ceiling: placement pass; upgrade path: Modifier.Node.
    this
        .onPlaced { coords ->
            coordsHolder[0] = coords
        }
        .pointerInput(key, longPressRequired) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = true)
                val pointerId = down.id
                val touchSlop = viewConfiguration.touchSlop
                val initialPosition = down.position
                var isDragStarted = false
                var isLongPressed = false
                var currentPosition = initialPosition

                // ponytail: 300ms launcher long-press threshold so scrolling is protected while drag/hold feels responsive; ceiling: 300ms constant; upgrade path: user configurable long-press delay.
                val dragInitiationTimeoutMillis = if (longPressRequired) 300L else 200L
                // Additional stationary hold after long-press recognition before auto-opening app options while finger remains down (Pixel-style).
                val optionsPopupHoldTimeoutMillis = 350L
                try {
                    withTimeout(dragInitiationTimeoutMillis) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == pointerId }

                            if (change == null || change.changedToUp() || !change.pressed) {
                                // Tap released quickly within touchSlop
                                val releasePos = change?.position ?: down.position
                                val dist = (releasePos - initialPosition).getDistance()
                                if (dist <= touchSlop) {
                                    change?.consume()
                                    crispHaptics.click()
                                    onAppClick()
                                }
                                return@withTimeout
                            }

                            currentPosition = change.position
                            val dist = (currentPosition - initialPosition).getDistance()

                            // If user moves past touchSlop before the long-press timeout, user is SCROLLING the list!
                            // Exit cleanly without consuming so the parent scroll container handles scrolling effortlessly.
                            if (dist > touchSlop) {
                                return@withTimeout
                            }
                        }
                    }
                } catch (_: PointerEventTimeoutCancellationException) {
                    isLongPressed = true
                } catch (_: TimeoutCancellationException) {
                    isLongPressed = true
                }

                // If user released quickly (tap executed), end gesture
                if (!isLongPressed) {
                    return@awaitEachGesture
                }

                // Provide crisp haptic feedback on long-press hold
                crispHaptics.heavyClick()

                // Phase 2a: Pre-drag window — move past touchSlop to drag, lift to open options,
                // or keep holding stationary until optionsPopupHoldTimeoutMillis to pop up options while still holding.
                var lastPosition = currentPosition
                var isGestureHandled = false
                var shouldOpenOptionsOnTimeout = false
                try {
                    withTimeout(optionsPopupHoldTimeoutMillis) {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId }
                            if (change == null) {
                                isGestureHandled = true
                                return@withTimeout
                            }

                            if (change.changedToUp() || !change.pressed) {
                                change.consume()
                                onAppLongClick()
                                isGestureHandled = true
                                return@withTimeout
                            }

                            val newPosition = change.position
                            val totalMovement = (newPosition - initialPosition).getDistance()
                            if (totalMovement > touchSlop) {
                                isDragStarted = true
                                crispHaptics.dragStart()
                                val rootPos = (coordsHolder[0]?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero) + newPosition
                                onDragStart(rootPos)
                                lastPosition = newPosition
                                change.consume()
                                return@withTimeout
                            }

                            change.consume()
                        }
                    }
                } catch (_: PointerEventTimeoutCancellationException) {
                    shouldOpenOptionsOnTimeout = true
                } catch (_: TimeoutCancellationException) {
                    shouldOpenOptionsOnTimeout = true
                }

                if (shouldOpenOptionsOnTimeout && !isDragStarted && !isGestureHandled) {
                    crispHaptics.confirm()
                    onAppLongClick()
                    return@awaitEachGesture
                }

                if (isGestureHandled && !isDragStarted) {
                    return@awaitEachGesture
                }

                // Phase 2b: Active drag tracking (streaming drag deltas until release)
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == pointerId }
                        if (change == null) {
                            if (isDragStarted) {
                                isDragStarted = false
                                onDragEnd(false)
                            }
                            break
                        }

                        if (change.changedToUp() || !change.pressed) {
                            if (isDragStarted) {
                                isDragStarted = false
                                crispHaptics.dragEnd()
                                onDragEnd(true)
                            }
                            change.consume()
                            break
                        }

                        val newPosition = change.position
                        val dragAmount = newPosition - lastPosition
                        lastPosition = newPosition

                        if (dragAmount != Offset.Zero) {
                            onDrag(dragAmount)
                        }

                        change.consume()
                    }
                } finally {
                    if (isDragStarted) {
                        isDragStarted = false
                        onDragEnd(false)
                    }
                }
            }
        }
}
