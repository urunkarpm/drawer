package com.urunkarpm.drawer.service

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.urunkarpm.drawer.core.data.notification.NotificationBridge
import com.urunkarpm.drawer.core.model.NotificationItem
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationListenerEntryPoint {
    fun notificationBridge(): NotificationBridge
}

class DrawerNotificationListener : NotificationListenerService() {

    private val bridge: NotificationBridge by lazy {
        EntryPointAccessors.fromApplication(
            applicationContext,
            NotificationListenerEntryPoint::class.java
        ).notificationBridge()
    }

    private val appLabelCache = ConcurrentHashMap<String, String>()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var refreshJob: Job? = null

    private fun scheduleRefresh() {
        refreshJob?.cancel()
        refreshJob = serviceScope.launch {
            delay(200L)
            refreshNotifications()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        refreshJob?.cancel()
        serviceScope.cancel()
        appLabelCache.clear()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        bridge.setServiceConnected(true)
        bridge.onGetPendingIntent = { key ->
            try {
                activeNotifications?.find { it.key == key }?.notification?.contentIntent
            } catch (_: Throwable) { null }
        }
        bridge.onGetPackageName = { key ->
            try {
                activeNotifications?.find { it.key == key }?.packageName
            } catch (_: Throwable) { null }
        }
        bridge.onDismissNotification = { key ->
            try {
                cancelNotification(key)
                refreshNotifications()
            } catch (_: Throwable) {}
        }
        bridge.onMarkNotificationAsRead = { key ->
            try {
                val sbn = activeNotifications?.find { it.key == key }
                if (sbn != null) {
                    val actions = sbn.notification?.actions
                    if (actions != null) {
                        for (action in actions) {
                            val isSemanticRead = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                                action.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ
                            } else false
                            val titleStr = action.title?.toString()?.lowercase() ?: ""
                            val isTitleRead = titleStr.contains("mark as read") ||
                                              titleStr.contains("mark read") ||
                                              titleStr == "read"
                            if (isSemanticRead || isTitleRead) {
                                try {
                                    val options = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                        android.app.ActivityOptions.makeBasic().apply {
                                            pendingIntentBackgroundActivityStartMode = android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                                        }.toBundle()
                                    } else null
                                    action.actionIntent?.send(this, 0, null, null, null, null, options)
                                    break
                                } catch (_: Throwable) {}
                            }
                        }
                    }
                }
                cancelNotification(key)
                refreshNotifications()
            } catch (_: Throwable) {}
        }
        bridge.onClearAllNotifications = {
            try {
                cancelAllNotifications()
                refreshNotifications()
            } catch (_: Throwable) {}
        }
        bridge.onOpenNotification = { key ->
            try {
                val sbn = activeNotifications?.find { it.key == key }
                if (sbn != null) {
                    val pendingIntent = sbn.notification?.contentIntent
                    if (pendingIntent != null) {
                        val options = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            android.app.ActivityOptions.makeBasic().apply {
                                pendingIntentBackgroundActivityStartMode = android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                            }.toBundle()
                        } else null

                        try {
                            pendingIntent.send(this, 0, null, null, null, null, options)
                        } catch (_: Throwable) {
                            val launchIntent = packageManager.getLaunchIntentForPackage(sbn.packageName)
                            if (launchIntent != null) {
                                launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                                startActivity(launchIntent)
                            }
                        }
                    } else {
                        val launchIntent = packageManager.getLaunchIntentForPackage(sbn.packageName)
                        if (launchIntent != null) {
                            launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                            startActivity(launchIntent)
                        }
                    }
                }
            } catch (_: Throwable) {}
        }
        bridge.onRebindRequest = {
            try {
                requestRebind(ComponentName(this, DrawerNotificationListener::class.java))
            } catch (_: Throwable) {}
        }
        refreshNotifications()
        scheduleRefresh()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        refreshJob?.cancel()
        bridge.setServiceConnected(false)
        bridge.updateNotifications(emptyList())
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        scheduleRefresh()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        scheduleRefresh()
    }

    private fun refreshNotifications() {
        try {
            val sbnList = try {
                activeNotifications ?: return
            } catch (_: Throwable) {
                return
            }

            // Filter out redundant group summary notifications ONLY when child notifications for that specific group exist
            val nonSummaryGroupKeys = sbnList
                .filter { (it.notification.flags and Notification.FLAG_GROUP_SUMMARY) == 0 }
                .mapNotNull { it.groupKey }
                .toSet()

            val filteredSbns = sbnList.filter { sbn ->
                val isSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
                if (isSummary) {
                    val hasChildrenInGroup = sbn.groupKey?.let { it in nonSummaryGroupKeys } ?: false
                    !hasChildrenInGroup
                } else {
                    true
                }
            }

            val items = filteredSbns.mapNotNull { sbn ->
                try {
                    val appName = appLabelCache.getOrPut(sbn.packageName) {
                        try {
                            val appInfo = packageManager.getApplicationInfo(sbn.packageName, 0)
                            packageManager.getApplicationLabel(appInfo).toString()
                        } catch (_: Exception) {
                            sbn.packageName
                        }
                    }
                    val extras = sbn.notification.extras
                    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.takeIf { it.isNotBlank() }
                        ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()?.takeIf { it.isNotBlank() }
                        ?: extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.takeIf { it.isNotBlank() }
                        ?: sbn.notification.tickerText?.toString()?.takeIf { it.isNotBlank() }
                        ?: appName

                    val textLines = try {
                        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                            ?.filterNotNull()
                            ?.map { it.toString().trim() }
                            ?.filter { it.isNotBlank() }
                            ?.joinToString("\n")
                    } catch (_: Exception) {
                        null
                    }

                    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.takeIf { it.isNotBlank() }
                        ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.takeIf { it.isNotBlank() }
                        ?: textLines?.takeIf { it.isNotBlank() }
                        ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.takeIf { it.isNotBlank() }
                        ?: extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()?.takeIf { it.isNotBlank() }
                        ?: extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString()?.takeIf { it.isNotBlank() }
                        ?: sbn.notification.tickerText?.toString()?.takeIf { it.isNotBlank() }
                        ?: ""

                    NotificationItem(
                        key = sbn.key,
                        packageName = sbn.packageName,
                        appName = appName,
                        title = title,
                        text = text,
                        postTimeMillis = sbn.postTime,
                        isClearable = sbn.isClearable
                    )
                } catch (_: Exception) {
                    null
                }
            }

            // ponytail: deduplicate notifications with identical (packageName, title, text) by picking newest; if text is blank, preserve distinct items by key; ceiling: drops intentional twin alerts from same app; upgrade path: match sub-second postTime window.
            val distinctItems = items
                .groupBy {
                    if (it.text.isNotBlank()) {
                        Triple(it.packageName, it.title.trim(), it.text.trim())
                    } else {
                        Triple(it.packageName, it.title.trim(), it.key)
                    }
                }
                .map { (_, duplicates) -> duplicates.maxByOrNull { it.postTimeMillis } ?: duplicates.first() }
                .distinctBy { it.key }

            bridge.updateNotifications(distinctItems)
        } catch (_: SecurityException) {
            bridge.updateNotifications(emptyList())
        }
    }
}

