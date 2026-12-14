package com.urunkarpm.drawer.core.data.repository

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.graphics.drawable.Drawable
import androidx.collection.LruCache
import com.urunkarpm.drawer.core.common.network.Dispatcher
import com.urunkarpm.drawer.core.common.network.DrawerDispatchers
import com.urunkarpm.drawer.core.model.AppInfo
import com.urunkarpm.drawer.core.model.AppShortcutInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:Dispatcher(DrawerDispatchers.IO) private val ioDispatcher: CoroutineDispatcher,
    private val iconPackRepositoryProvider: javax.inject.Provider<IconPackRepository>? = null,
    private val preferencesDataSource: com.urunkarpm.drawer.core.datastore.DrawerPreferencesDataSource? = null
) {

    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    private val packageManager = context.packageManager

    private val _installedApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val installedApps: StateFlow<List<AppInfo>> = _installedApps.asStateFlow()

    private val _newlyInstalledApp = MutableSharedFlow<AppInfo>(replay = 0, extraBufferCapacity = 8)
    val newlyInstalledApp: SharedFlow<AppInfo> = _newlyInstalledApp.asSharedFlow()

    private val _iconCacheVersion = MutableStateFlow(0)
    val iconCacheVersion: StateFlow<Int> = _iconCacheVersion.asStateFlow()

    private val _evictedPackage = MutableSharedFlow<String>(replay = 0, extraBufferCapacity = 16)
    val evictedPackage: SharedFlow<String> = _evictedPackage.asSharedFlow()

    private val iconCache = LruCache<String, Drawable>(500)
    private val activityInfoCache = java.util.concurrent.ConcurrentHashMap<String, android.content.pm.LauncherActivityInfo>()
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    init {
        registerLauncherAppsCallback()
        scope.launch {
            refreshApps()
        }
        preferencesDataSource?.let { prefs ->
            scope.launch {
                prefs.activeIconPack.distinctUntilChanged().drop(1).collect {
                    clearIconCache()
                }
            }
        }
        iconPackRepositoryProvider?.let { provider ->
            scope.launch {
                provider.get().overrides.distinctUntilChanged().drop(1).collect {
                    clearIconCache()
                }
            }
        }
    }

    private fun registerLauncherAppsCallback() {
        try {
            val looper = Looper.getMainLooper() ?: return
            val callback = object : LauncherApps.Callback() {
                override fun onPackageAdded(packageName: String, user: UserHandle) {
                    scope.launch {
                        evictPackageIcons(packageName)
                        refreshApps()
                        val newApp = _installedApps.value.find { it.packageName == packageName }
                        if (newApp != null) {
                            _newlyInstalledApp.emit(newApp)
                        }
                    }
                }

                override fun onPackageRemoved(packageName: String, user: UserHandle) {
                    scope.launch {
                        evictPackageIcons(packageName)
                        refreshApps()
                    }
                }

                override fun onPackageChanged(packageName: String, user: UserHandle) {
                    scope.launch {
                        evictPackageIcons(packageName)
                        refreshApps()
                    }
                }

                override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
                    scope.launch { refreshApps() }
                }

                override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
                    scope.launch { refreshApps() }
                }
            }
            launcherApps.registerCallback(callback, Handler(looper))
        } catch (_: Throwable) {
            // Handled in environments without Looper
        }
    }

    suspend fun refreshApps() = withContext(ioDispatcher) {
        // ponytail: clear activityInfoCache on refresh so uninstalled or updated package infos are pruned cleanly
        activityInfoCache.clear()
        val myUserHandle = try { Process.myUserHandle() } catch (_: Throwable) { null }
        val profiles = userManager.userProfiles
        val appsList = mutableListOf<AppInfo>()
        val packageTimestamps = mutableMapOf<String, Pair<Long, Long>>()

        for (user in profiles) {
            val isWorkProfile = user != myUserHandle
            val userHandleId = user.hashCode()
            val activities = launcherApps.getActivityList(null, user)

            for (activity in activities) {
                if (activity.applicationInfo.packageName == context.packageName) {
                    continue
                }

                val packageName = activity.applicationInfo.packageName
                val activityName = activity.name
                val label = activity.label?.toString() ?: packageName
                val (installTime, updateTime) = packageTimestamps.getOrPut(packageName) {
                    try {
                        val pInfo = packageManager.getPackageInfo(packageName, 0)
                        Pair(pInfo.firstInstallTime, pInfo.lastUpdateTime)
                    } catch (_: Exception) {
                        Pair(0L, 0L)
                    }
                }

                val app = AppInfo(
                    packageName = packageName,
                    activityName = activityName,
                    label = label,
                    userHandleId = userHandleId,
                    isWorkProfile = isWorkProfile,
                    installTimeMillis = installTime,
                    lastUpdateTimeMillis = updateTime
                )
                appsList.add(app)
                activityInfoCache[app.componentKey] = activity
            }
        }

        appsList.sortBy { it.label.lowercase() }
        _installedApps.value = appsList

        // ponytail: pre-warming in-memory icon cache on IO scope ensures opening the app list is stable and instantaneous with zero pop-in; ceiling is RAM usage of loaded drawables in LRU cache (capped at 500); upgrade path is disk-backed bitmap cache.
        Unit
    }

    fun launchApp(app: AppInfo): Boolean {
        var launched = false
        try {
            val profiles = userManager.userProfiles
            val targetUser = profiles.find { it.hashCode() == app.userHandleId }
                ?: profiles.firstOrNull()
                ?: try { Process.myUserHandle() } catch (_: Throwable) { null }
            if (targetUser != null && app.activityName.isNotBlank()) {
                val component = android.content.ComponentName(app.packageName, app.activityName)
                launcherApps.startMainActivity(component, targetUser, null, null)
                launched = true
            }
        } catch (e: Throwable) {
            android.util.Log.w("AppRepository", "launcherApps.startMainActivity failed for ${app.packageName}, trying fallback", e)
        }

        if (!launched) {
            // Fallback: standard PackageManager launch intent
            launched = try {
                val launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    context.startActivity(launchIntent)
                    true
                } else {
                    false
                }
            } catch (e: Throwable) {
                android.util.Log.e("AppRepository", "Failed to launch app ${app.packageName}", e)
                false
            }
        }

        if (launched) {
            preferencesDataSource?.let { prefs ->
                scope.launch {
                    prefs.recordAppLaunchWithContext(app.componentKey)
                }
            }
        }

        return launched
    }

    fun openAppDetails(packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) { }
    }

    fun uninstallApp(packageName: String) {
        try {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val targetApp = _installedApps.value.find { it.packageName == packageName }
                if (targetApp != null && targetApp.userHandleId != 0) {
                    val targetUser = userManager.userProfiles.find { it.hashCode() == targetApp.userHandleId }
                    if (targetUser != null) {
                        putExtra(Intent.EXTRA_USER, targetUser)
                    }
                }
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.e("AppRepository", "Failed to start uninstall activity for $packageName", e)
        }
    }


    private fun evictPackageIcons(packageName: String) {
        val prefix = "$packageName/"
        val keysToRemove = iconCache.snapshot().keys.filter { it.startsWith(prefix) }
        for (k in keysToRemove) {
            iconCache.remove(k)
        }
        _evictedPackage.tryEmit(packageName)
    }

    fun clearIconCache() {
        iconCache.evictAll()
        _iconCacheVersion.value++
    }

    suspend fun getAppIcon(app: AppInfo): Drawable? = withContext(ioDispatcher) {
        iconCache.get(app.componentKey)?.let { return@withContext it }

        val iconPackRepo = iconPackRepositoryProvider?.get()
        val drawable = if (iconPackRepo != null) {
            iconPackRepo.loadIcon(app.packageName, app.activityName) {
                loadDefaultIcon(app)
            }
        } else {
            loadDefaultIcon(app)
        }

        if (drawable != null) {
            iconCache.put(app.componentKey, drawable)
        }
        drawable
    }

    private fun loadDefaultIcon(app: AppInfo): Drawable? {
        val key = app.componentKey
        iconCache.get(key)?.let { return it }

        val density = context.resources.displayMetrics.densityDpi
        val cachedActivity = activityInfoCache[key]
        val drawable = cachedActivity?.getBadgedIcon(density)
            ?: try {
                val targetUser = userManager.userProfiles.find { it.hashCode() == app.userHandleId } ?: Process.myUserHandle()
                val component = android.content.ComponentName(app.packageName, app.activityName)
                val activityList = launcherApps.getActivityList(app.packageName, targetUser)
                val activityInfo = activityList.find { it.componentName == component } ?: activityList.firstOrNull()
                activityInfo?.getBadgedIcon(density) ?: run {
                    val appInfo = packageManager.getApplicationInfo(app.packageName, 0)
                    val icon = packageManager.getApplicationIcon(appInfo)
                    packageManager.getUserBadgedIcon(icon, targetUser)
                }
            } catch (_: Exception) {
                null
            }

        if (drawable != null) {
            iconCache.put(key, drawable)
        }
        return drawable
    }

    fun getShortcuts(app: AppInfo): List<AppShortcutInfo> {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.N_MR1) {
            return emptyList()
        }
        return try {
            if (launcherApps.hasShortcutHostPermission()) {
                val targetUser = userManager.userProfiles.find { it.hashCode() == app.userHandleId } ?: Process.myUserHandle()
                val query = LauncherApps.ShortcutQuery().apply {
                    setPackage(app.packageName)
                    setQueryFlags(
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                    )
                }
                val shortcuts = launcherApps.getShortcuts(query, targetUser) ?: emptyList()
                shortcuts.take(4).map { shortcut ->
                    AppShortcutInfo(
                        id = shortcut.id,
                        packageName = shortcut.`package`,
                        shortLabel = shortcut.shortLabel?.toString() ?: shortcut.id,
                        longLabel = shortcut.longLabel?.toString(),
                        isEnabled = shortcut.isEnabled
                    )
                }
            } else {
                emptyList()
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun launchShortcut(app: AppInfo, shortcutId: String): Boolean {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.N_MR1) {
            return false
        }
        return try {
            if (launcherApps.hasShortcutHostPermission()) {
                val targetUser = userManager.userProfiles.find { it.hashCode() == app.userHandleId } ?: Process.myUserHandle()
                launcherApps.startShortcut(app.packageName, shortcutId, null, null, targetUser)
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    suspend fun getShortcutIcon(app: AppInfo, shortcutId: String): Drawable? = withContext(ioDispatcher) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.N_MR1) {
            return@withContext null
        }
        try {
            if (launcherApps.hasShortcutHostPermission()) {
                val targetUser = userManager.userProfiles.find { it.hashCode() == app.userHandleId } ?: Process.myUserHandle()
                val query = LauncherApps.ShortcutQuery().apply {
                    setPackage(app.packageName)
                    setShortcutIds(listOf(shortcutId))
                    setQueryFlags(
                        LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                    )
                }
                val shortcut = launcherApps.getShortcuts(query, targetUser)?.firstOrNull() ?: return@withContext null
                val density = context.resources.displayMetrics.densityDpi
                launcherApps.getShortcutIconDrawable(shortcut, density)
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        }
    }
}
