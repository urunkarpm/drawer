package com.urunkarpm.drawer.feature.todo.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.urunkarpm.drawer.core.designsystem.animation.FluidSpringPhysics
import com.urunkarpm.drawer.core.designsystem.haptics.LocalCrispHaptics
import com.urunkarpm.drawer.feature.todo.TodoFilter

@Composable
fun TodoFilterChips(
    selectedFilter: TodoFilter,
    onFilterSelected: (TodoFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val crispHaptics = LocalCrispHaptics.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TodoFilter.entries.forEach { filter ->
            val label = when (filter) {
                TodoFilter.ALL -> "All"
                TodoFilter.HIGH_PRIORITY -> "High priority"
                TodoFilter.DUE_TODAY -> "Due today"
                TodoFilter.NEARBY -> "Nearby"
                TodoFilter.DONE -> "Done"
                TodoFilter.STATS -> "Stats"
            }
            val isSelected = filter == selectedFilter
            val chipInteraction = remember { MutableInteractionSource() }

            val containerColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.50f)
                },
                animationSpec = FluidSpringPhysics.fluidSpring(),
                label = "chipContainerColor"
            )
            val borderColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)
                },
                animationSpec = FluidSpringPhysics.fluidSpring(),
                label = "chipBorderColor"
            )
            val labelColor by animateColorAsState(
                targetValue = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = FluidSpringPhysics.fluidSpring(),
                label = "chipLabelColor"
            )

            Surface(
                onClick = {
                    crispHaptics.tick()
                    onFilterSelected(filter)
                },
                interactionSource = chipInteraction,
                shape = RoundedCornerShape(12.dp),
                color = containerColor,
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.elasticPressScale(chipInteraction, pressedScale = 0.93f)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = labelColor,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}
