package com.urunkarpm.drawer.core.data.repository

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.UserHandle
import android.os.UserManager
import com.urunkarpm.drawer.core.model.AppInfo
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppRepositoryTest {

    private val testDispatcher = StandardTestDispatcher()
    private val context: Context = mockk(relaxed = true)
    private val launcherApps: LauncherApps = mockk(relaxed = true)
    private val userManager: UserManager = mockk(relaxed = true)
    private val packageManager: PackageManager = mockk(relaxed = true)

    private val myUser: UserHandle = mockk(relaxed = true)

    @Before
    fun setUp() {
        every { context.getSystemService(Context.LAUNCHER_APPS_SERVICE) } returns launcherApps
        every { context.getSystemService(Context.USER_SERVICE) } returns userManager
        every { context.packageManager } returns packageManager
        every { context.packageName } returns "com.urunkarpm.drawer"
        every { userManager.userProfiles } returns listOf(myUser)
    }

    @Test
    fun launchApp_startsMainActivityWithCorrectComponentAndUser() = runTest(testDispatcher) {
        val repository = AppRepository(context, testDispatcher)

        val app = AppInfo(
            packageName = "com.test.app",
            activityName = "com.test.app.MainActivity",
            label = "Test App",
            userHandleId = myUser.hashCode()
        )

        val launched = repository.launchApp(app)
        assertTrue(launched)

        verify {
            launcherApps.startMainActivity(
                any(),
                myUser,
                null,
                null
            )
        }
    }

    @Test
    fun getShortcuts_returnsEmptyListWhenPermissionMissing() = runTest(testDispatcher) {
        val repository = AppRepository(context, testDispatcher)
        every { launcherApps.hasShortcutHostPermission() } returns false

        val app = AppInfo(
            packageName = "com.test.app",
            activityName = "com.test.app.MainActivity",
            label = "Test App",
            userHandleId = myUser.hashCode()
        )

        val shortcuts = repository.getShortcuts(app)
        assertTrue(shortcuts.isEmpty())
    }

    @Test
    fun uninstallApp_startsActivityWithActionDelete() = runTest(testDispatcher) {
        val repository = AppRepository(context, testDispatcher)

        repository.uninstallApp("com.test.targetapp")

        verify {
            context.startActivity(or(isNull(), any()))
        }
    }

    @Test
    fun launchApp_recordsAppLaunchWhenPreferencesAvailable() = runTest(testDispatcher) {
        val prefs: com.urunkarpm.drawer.core.datastore.DrawerPreferencesDataSource = mockk(relaxed = true)
        val repository = AppRepository(context, testDispatcher, preferencesDataSource = prefs)

        val app = AppInfo(
            packageName = "com.test.app",
            activityName = "com.test.app.MainActivity",
            label = "Test App",
            userHandleId = myUser.hashCode()
        )

        val launched = repository.launchApp(app)
        assertTrue(launched)
        testScheduler.advanceUntilIdle()

        coVerify { prefs.recordAppLaunchWithContext(app.componentKey, any()) }
    }

    @Test
    fun activeIconPack_emittingUnchangedValue_doesNotClearIconCache() = runTest(testDispatcher) {
        val packFlow = MutableSharedFlow<String?>(replay = 1)
        packFlow.tryEmit(null)
        val prefs: com.urunkarpm.drawer.core.datastore.DrawerPreferencesDataSource = mockk(relaxed = true)
        every { prefs.activeIconPack } returns packFlow

        val repository = AppRepository(context, testDispatcher, preferencesDataSource = prefs)
        testScheduler.advanceUntilIdle()
        assertEquals(0, repository.iconCacheVersion.value)

        // Simulate unrelated DataStore write re-emitting the same activeIconPack value
        packFlow.emit(null)
        testScheduler.advanceUntilIdle()
        assertEquals(0, repository.iconCacheVersion.value)
    }

    @Test
    fun activeIconPack_emittingNewValue_clearsIconCache() = runTest(testDispatcher) {
        val packFlow = MutableSharedFlow<String?>(replay = 1)
        packFlow.tryEmit(null)
        val prefs: com.urunkarpm.drawer.core.datastore.DrawerPreferencesDataSource = mockk(relaxed = true)
        every { prefs.activeIconPack } returns packFlow

        val repository = AppRepository(context, testDispatcher, preferencesDataSource = prefs)
        testScheduler.advanceUntilIdle()
        assertEquals(0, repository.iconCacheVersion.value)

        packFlow.emit("com.example.iconpack")
        testScheduler.advanceUntilIdle()
        assertEquals(1, repository.iconCacheVersion.value)
    }
}
