package com.urunkarpm.drawer.feature.home.component

import android.appwidget.AppWidgetHostView
import android.os.Bundle
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.urunkarpm.drawer.core.common.widget.DrawerWidgetHostManager
import com.urunkarpm.drawer.core.model.WidgetDrawer
import com.urunkarpm.drawer.core.model.WidgetItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.filled.MoreVert
import com.urunkarpm.drawer.core.designsystem.theme.LocalHeaderFontFamily

private val widgetAppLabelCache = java.util.concurrent.ConcurrentHashMap<String, String>()

sealed class StandaloneRowItem {
    data class Single(val widget: WidgetItem, val index: Int) : StandaloneRowItem()
    data class PairRow(val left: WidgetItem, val leftIndex: Int, val right: WidgetItem, val rightIndex: Int) : StandaloneRowItem()
}

@Composable
fun WidgetsPage(
    drawers: List<WidgetDrawer>,
    standaloneWidgets: List<WidgetItem>,
    widgetHostManager: DrawerWidgetHostManager,
    onAddWidgetClick: (targetDrawerId: String?) -> Unit,
    onCreateDrawer: (title: String, iconName: String, colorHex: String) -> Unit,
    onUpdateDrawer: (drawer: WidgetDrawer) -> Unit,
    onToggleDrawerExpand: (drawerId: String) -> Unit,
    onCollapseAllDrawers: () -> Unit = {},
    onDeleteDrawer: (drawerId: String, deleteChildren: Boolean) -> Unit,
    onDeleteWidget: (id: String, appWidgetId: Int) -> Unit,
    onMoveWidget: (index: Int, up: Boolean) -> Unit,
    onMoveDrawer: (index: Int, up: Boolean) -> Unit = { _, _ -> },
    onUpdateWidgetSpan: (id: String, spanX: Int, spanY: Int, heightDp: Int) -> Unit,
    onMoveWidgetToDrawer: (widgetId: String, drawerId: String?) -> Unit,
    onReorderWidgetInDrawer: (drawerId: String, fromIndex: Int, toIndex: Int) -> Unit,
    lockLayout: Boolean = false,
    hideDrawerIcons: Boolean = false,
    drawerTitleAnimation: String = "ACCENT_POP",
    drawerIconStyle: String = "NEUTRAL",
    surfaceThemeStyle: String = "LIQUID_GLASS",
    isMesmerizingGlow: Boolean = true,
    surfaceOpacity: Float = 0.65f,
    surfaceStrokeOpacity: Float = 0.40f,
    onBackToHome: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp
    val horizontalPadding = if (screenWidth < 360) 12.dp else if (screenWidth >= 840) 24.dp else 16.dp

    var showCreateDrawerDialog by remember { mutableStateOf(false) }
    var drawerBeingEdited by remember { mutableStateOf<WidgetDrawer?>(null) }
    var widgetToResize by remember { mutableStateOf<WidgetItem?>(null) }
    var widgetToMoveDrawer by remember { mutableStateOf<WidgetItem?>(null) }
    var showAddMenu by remember { mutableStateOf(false) }

    // Group standalone 2-column widgets into pairs
    val rowItems = remember(standaloneWidgets) {
        val rows = mutableListOf<StandaloneRowItem>()
        var i = 0
        while (i < standaloneWidgets.size) {
            val curr = standaloneWidgets[i]
            if (curr.spanX <= 2 && i + 1 < standaloneWidgets.size && standaloneWidgets[i + 1].spanX <= 2) {
                rows.add(StandaloneRowItem.PairRow(curr, i, standaloneWidgets[i + 1], i + 1))
                i += 2
            } else {
                rows.add(StandaloneRowItem.Single(curr, i))
                i++
            }
        }
        rows
    }

    val isEmpty = drawers.isEmpty() && standaloneWidgets.isEmpty()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
        ) {
            if (isEmpty) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Widgets,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Workspace Widgets",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Organize widgets into structured categorical drawers or pin standalone workspace metrics.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = { onAddWidgetClick(null) },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Widget")
                        }

                        OutlinedButton(
                            onClick = { showCreateDrawerDialog = true },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Drawer")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Header Bar
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable { onBackToHome() }
                            ) {
                                Text(
                                    text = "Widgets Feed",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                    contentDescription = "Return to Home",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }

                            if (!lockLayout) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    // New Drawer Button
                                    Surface(
                                        onClick = { showCreateDrawerDialog = true },
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CreateNewFolder,
                                                contentDescription = "New Drawer",
                                                modifier = Modifier.size(15.dp),
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Drawer",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    // Add Widget Button
                                    Box {
                                        Surface(
                                            onClick = {
                                                if (drawers.isEmpty()) {
                                                    onAddWidgetClick(null)
                                                } else {
                                                    showAddMenu = true
                                                }
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Add,
                                                    contentDescription = "Add Widget",
                                                    modifier = Modifier.size(15.dp),
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Add",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }

                                        DropdownMenu(
                                            expanded = showAddMenu,
                                            onDismissRequest = { showAddMenu = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Add as Standalone Widget") },
                                                leadingIcon = { Icon(Icons.Default.Widgets, contentDescription = null) },
                                                onClick = {
                                                    showAddMenu = false
                                                    onAddWidgetClick(null)
                                                }
                                            )
                                            drawers.forEach { drawer ->
                                                DropdownMenuItem(
                                                    text = { Text("Add to \"${drawer.title}\"") },
                                                    leadingIcon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                                                    onClick = {
                                                        showAddMenu = false
                                                        onAddWidgetClick(drawer.id)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 1. Widget Drawers (iPod Cover Flow stacks)
                    itemsIndexed(
                        items = drawers,
                        key = { _, it -> it.id }
                    ) { index, drawer ->
                        WidgetDrawerCard(
                            drawer = drawer,
                            drawerIndex = index,
                            totalDrawers = drawers.size,
                            widgetHostManager = widgetHostManager,
                            onToggleExpand = { onToggleDrawerExpand(drawer.id) },
                            onAddWidgetClick = { onAddWidgetClick(drawer.id) },
                            onEditDrawer = { drawerBeingEdited = drawer },
                            onMoveUp = { onMoveDrawer(index, true) },
                            onMoveDown = { onMoveDrawer(index, false) },
                            onDeleteDrawer = { deleteChildren -> onDeleteDrawer(drawer.id, deleteChildren) },
                            onDeleteWidget = onDeleteWidget,
                            onExtractWidget = { wId -> onMoveWidgetToDrawer(wId, null) },
                            onResizeWidget = { w -> widgetToResize = w },
                            onReorderWidget = { fromIdx, toIdx -> onReorderWidgetInDrawer(drawer.id, fromIdx, toIdx) },
                            lockLayout = lockLayout,
                            hideDrawerIcons = hideDrawerIcons,
                            surfaceThemeStyle = surfaceThemeStyle,
                            isMesmerizingGlow = isMesmerizingGlow,
                            surfaceOpacity = surfaceOpacity,
                            surfaceStrokeOpacity = surfaceStrokeOpacity,
                            drawerTitleAnimation = drawerTitleAnimation,
                            drawerIconStyle = drawerIconStyle
                        )
                    }

                    // 2. Standalone Widgets (4-column responsive grid flow)
                    itemsIndexed(
                        items = rowItems,
                        key = { index, item ->
                            when (item) {
                                is StandaloneRowItem.Single -> "single_${item.widget.id}"
                                is StandaloneRowItem.PairRow -> "pair_${item.left.id}_${item.right.id}"
                            }
                        }
                    ) { _, rowItem ->
                        when (rowItem) {
                            is StandaloneRowItem.Single -> {
                                val widget = rowItem.widget
                                val isCompact = widget.spanX <= 2
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = if (isCompact) Alignment.CenterStart else Alignment.Center
                                ) {
                                    Box(
                                        modifier = if (isCompact)
                                            Modifier.fillMaxWidth(0.5f).padding(end = 6.dp)
                                        else
                                            Modifier.fillMaxWidth()
                                    ) {
                                        StandaloneWidgetCardItem(
                                            widget = widget,
                                            index = rowItem.index,
                                            totalWidgets = standaloneWidgets.size,
                                            drawers = drawers,
                                            widgetHostManager = widgetHostManager,
                                            onDelete = { onDeleteWidget(widget.id, widget.appWidgetId) },
                                            onMoveUp = { onMoveWidget(rowItem.index, true) },
                                            onMoveDown = { onMoveWidget(rowItem.index, false) },
                                            onResize = { widgetToResize = widget },
                                            onMoveToDrawer = { widgetToMoveDrawer = widget },
                                            lockLayout = lockLayout
                                        )
                                    }
                                }
                            }
                            is StandaloneRowItem.PairRow -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        StandaloneWidgetCardItem(
                                            widget = rowItem.left,
                                            index = rowItem.leftIndex,
                                            totalWidgets = standaloneWidgets.size,
                                            drawers = drawers,
                                            widgetHostManager = widgetHostManager,
                                            onDelete = { onDeleteWidget(rowItem.left.id, rowItem.left.appWidgetId) },
                                            onMoveUp = { onMoveWidget(rowItem.leftIndex, true) },
                                            onMoveDown = { onMoveWidget(rowItem.leftIndex, false) },
                                            onResize = { widgetToResize = rowItem.left },
                                            onMoveToDrawer = { widgetToMoveDrawer = rowItem.left },
                                            lockLayout = lockLayout
                                        )
                                    }
                                    Box(modifier = Modifier.weight(1f)) {
                                        StandaloneWidgetCardItem(
                                            widget = rowItem.right,
                                            index = rowItem.rightIndex,
                                            totalWidgets = standaloneWidgets.size,
                                            drawers = drawers,
                                            widgetHostManager = widgetHostManager,
                                            onDelete = { onDeleteWidget(rowItem.right.id, rowItem.right.appWidgetId) },
                                            onMoveUp = { onMoveWidget(rowItem.rightIndex, true) },
                                            onMoveDown = { onMoveWidget(rowItem.rightIndex, false) },
                                            onResize = { widgetToResize = rowItem.right },
                                            onMoveToDrawer = { widgetToMoveDrawer = rowItem.right },
                                            lockLayout = lockLayout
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

    // Interactive Widget Resize Dialog
    widgetToResize?.let { widget ->
        WidgetResizeDialog(
            widget = widget,
            onDismiss = { widgetToResize = null },
            onApply = { spanX, spanY, heightDp ->
                onUpdateWidgetSpan(widget.id, spanX, spanY, heightDp)
                widgetToResize = null
            }
        )
    }

    // Move Widget to Drawer Dialog
    widgetToMoveDrawer?.let { widget ->
        AlertDialog(
            onDismissRequest = { widgetToMoveDrawer = null },
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = "Move into Drawer",
                    fontFamily = LocalHeaderFontFamily.current,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Select a drawer to add this widget to:")
                    drawers.forEach { d ->
                        Surface(
                            onClick = {
                                onMoveWidgetToDrawer(widget.id, d.id)
                                widgetToMoveDrawer = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(d.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    widgetToMoveDrawer = null
                    showCreateDrawerDialog = true
                }) {
                    Text("+ Create New Drawer")
                }
            },
            dismissButton = {
                TextButton(onClick = { widgetToMoveDrawer = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Create New Drawer Dialog
    if (showCreateDrawerDialog) {
        EditWidgetDrawerDialog(
            drawer = null,
            drawerIconStyle = drawerIconStyle,
            onDismissRequest = { showCreateDrawerDialog = false },
            onSave = { title, iconName, colorHex ->
                onCreateDrawer(title, iconName, colorHex)
                showCreateDrawerDialog = false
            }
        )
    }

    // Edit Drawer Dialog
    drawerBeingEdited?.let { drawerToEdit ->
        EditWidgetDrawerDialog(
            drawer = drawerToEdit,
            drawerIconStyle = drawerIconStyle,
            onDismissRequest = { drawerBeingEdited = null },
            onSave = { title, iconName, colorHex ->
                onUpdateDrawer(drawerToEdit.copy(title = title, iconName = iconName, colorHex = colorHex))
                drawerBeingEdited = null
            },
            onDelete = {
                onDeleteDrawer(drawerToEdit.id, false)
                drawerBeingEdited = null
            }
        )
    }
}

@Composable
private fun StandaloneWidgetCardItem(
    widget: WidgetItem,
    index: Int,
    totalWidgets: Int,
    drawers: List<WidgetDrawer>,
    widgetHostManager: DrawerWidgetHostManager,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onResize: () -> Unit,
    onMoveToDrawer: () -> Unit,
    lockLayout: Boolean
) {
    var showMenu by remember { mutableStateOf(false) }

    val appLabel = rememberWidgetAppLabel(widget.packageName)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.94f),
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Render the menu in a dedicated header row above AndroidView so OEM widget elevation/layers (e.g. Xiaomi MIUI/HyperOS) cannot occlude it.
            if (!lockLayout) {
                WidgetCardHeader(
                    appLabel = appLabel,
                    showMenuButton = true,
                    menuContentDescription = "Options",
                    expanded = showMenu,
                    onOpenMenu = { showMenu = true },
                    onDismissMenu = { showMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Resize Widget") },
                        leadingIcon = { Icon(Icons.Outlined.AspectRatio, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showMenu = false
                            onResize()
                        }
                    )
                    if (drawers.isNotEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Move into Drawer...") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = {
                                showMenu = false
                                onMoveToDrawer()
                            }
                        )
                    }
                    if (index > 0) {
                        DropdownMenuItem(
                            text = { Text("Move Up") },
                            leadingIcon = { Icon(Icons.Default.KeyboardArrowUp, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onMoveUp()
                            }
                        )
                    }
                    if (index < totalWidgets - 1) {
                        DropdownMenuItem(
                            text = { Text("Move Down") },
                            leadingIcon = { Icon(Icons.Default.KeyboardArrowDown, contentDescription = null) },
                            onClick = {
                                showMenu = false
                                onMoveDown()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete Widget", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }

            WidgetHostContainer(
                widget = widget,
                widgetHostManager = widgetHostManager,
                appLabel = appLabel,
                fallbackWidthDp = if (widget.spanX <= 2) 160 else 340,
                useMeasuredHeight = false,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(widget.heightDp.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .padding(4.dp)
            )
        }
    }
}

@Composable
internal fun rememberWidgetAppLabel(packageName: String): String {
    val context = LocalContext.current
    var appLabel by remember(packageName) {
        mutableStateOf(widgetAppLabelCache[packageName] ?: packageName)
    }
    LaunchedEffect(packageName) {
        if (!widgetAppLabelCache.containsKey(packageName)) {
            val label = withContext(Dispatchers.IO) {
                try {
                    val pm = context.packageManager
                    val app = pm.getApplicationInfo(packageName, 0)
                    pm.getApplicationLabel(app).toString()
                } catch (_: Exception) {
                    packageName
                }
            }
            widgetAppLabelCache[packageName] = label
            appLabel = label
        }
    }
    return appLabel
}

@Composable
internal fun WidgetHostContainer(
    widget: WidgetItem,
    widgetHostManager: DrawerWidgetHostManager,
    appLabel: String,
    fallbackWidthDp: Int,
    useMeasuredHeight: Boolean,
    modifier: Modifier = Modifier,
    androidViewModifier: Modifier = Modifier.fillMaxSize()
) {
    Box(modifier = modifier) {
        // Subtle branded loading placeholder beneath the widget view so user NEVER sees a blank void
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Widgets,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                )
                Text(
                    text = appLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
        }

        // Widget Host View (strictly isolated to widget.appWidgetId)
        AndroidView(
            factory = { ctx ->
                try {
                    var providerInfo = widgetHostManager.appWidgetManager.getAppWidgetInfo(widget.appWidgetId)
                    var targetWidgetId = widget.appWidgetId
                    if (providerInfo == null) {
                        val reboundId = widgetHostManager.rebindOrRestoreWidget(
                            packageName = widget.packageName,
                            providerClassName = widget.providerClassName,
                            existingAppWidgetId = widget.appWidgetId,
                            spanX = widget.spanX,
                            heightDp = widget.heightDp
                        )
                        if (reboundId != widget.appWidgetId) {
                            providerInfo = widgetHostManager.appWidgetManager.getAppWidgetInfo(reboundId)
                            if (providerInfo != null) {
                                targetWidgetId = reboundId
                            }
                        }
                    }
                    if (providerInfo == null) {
                        android.widget.TextView(ctx).apply {
                            text = "Widget unavailable (${widget.packageName})"
                            setPadding(32, 32, 32, 32)
                        }
                    } else {
                        val hostView = widgetHostManager.getOrCreateView(ctx, targetWidgetId)
                        hostView.layoutParams = android.view.ViewGroup.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        hostView
                    }
                } catch (_: Exception) {
                    android.widget.TextView(ctx).apply {
                        text = "Widget unavailable (${widget.packageName})"
                        setPadding(32, 32, 32, 32)
                    }
                }
            },
            update = { view ->
                if (view is AppWidgetHostView) {
                    view.layoutParams = android.view.ViewGroup.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    val density = view.resources.displayMetrics.density
                    val widthDp = if (view.width > 0) (view.width / density).toInt() else fallbackWidthDp
                    val heightDp = if (useMeasuredHeight && view.height > 0) (view.height / density).toInt() else widget.heightDp
                    val bundle = widgetHostManager.createWidgetOptionsBundle(widthDp, heightDp)
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        view.updateAppWidgetSize(bundle, listOf(android.util.SizeF(widthDp.toFloat(), heightDp.toFloat())))
                    } else {
                        @Suppress("DEPRECATION")
                        view.updateAppWidgetSize(bundle, widthDp, heightDp, widthDp, heightDp)
                    }
                    if (view.childCount == 0) {
                        widgetHostManager.triggerWidgetUpdate(view.appWidgetId)
                    }
                }
            },
            modifier = androidViewModifier
        )
    }
}

@Composable
internal fun WidgetCardHeader(
    appLabel: String,
    showMenuButton: Boolean,
    menuContentDescription: String,
    expanded: Boolean,
    onOpenMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    menuItems: @Composable ColumnScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = appLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        if (showMenuButton) {
            Box {
                Surface(
                    onClick = onOpenMenu,
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)),
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = menuContentDescription,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = onDismissMenu,
                    content = menuItems
                )
            }
        } else {
            Spacer(modifier = Modifier.size(26.dp))
        }
    }
}
