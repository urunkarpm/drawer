package com.urunkarpm.drawer.core.common.widget

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Looper
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DrawerWidgetHostManagerTest {

    private val context: Context = mockk(relaxed = true)
    private val appWidgetManager: AppWidgetManager = mockk(relaxed = true)
    private val looper: Looper = mockk(relaxed = true)

    @Before
    fun setUp() {
        mockkStatic(AppWidgetManager::class)
        every { AppWidgetManager.getInstance(any()) } returns appWidgetManager
        every { context.mainLooper } returns looper
        every { context.packageName } returns "com.urunkarpm.drawer"
        mockkConstructor(DrawerAppWidgetHost::class)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun createWidgetOptionsBundle_returnsNonNullBundle() {
        val manager = DrawerWidgetHostManager(context)
        val bundle = manager.createWidgetOptionsBundle(widthDp = 340, heightDp = 180)
        assertNotNull(bundle)
    }

    @Test
    fun onWidgetConfigured_invokesListenerAndClearsReference() {
        val manager = DrawerWidgetHostManager(context)
        var invokedResultCode = -1
        var invokedData: android.content.Intent? = null

        manager.onWidgetConfiguredListener = { resultCode, data ->
            invokedResultCode = resultCode
            invokedData = data
        }

        val testIntent = mockk<android.content.Intent>(relaxed = true)
        every { testIntent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) } returns 42

        manager.onWidgetConfigured(-1, testIntent)

        assertEquals(-1, invokedResultCode)
        assertEquals(42, invokedData?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1))
        assertNull(manager.onWidgetConfiguredListener)
    }

    @Test
    fun installedWidgetInfo_computesSpansCorrectly() {
        val info = InstalledWidgetInfo(
            providerInfo = mockk(relaxed = true),
            label = "Google Pay Scan QR",
            description = "Quick UPI QR scanner",
            spanX = 2,
            spanY = 2,
            minWidthDp = 150,
            minHeightDp = 110
        )

        assertEquals(2, info.spanX)
        assertEquals(2, info.spanY)
        assertEquals("Google Pay Scan QR", info.label)
        assertEquals("Quick UPI QR scanner", info.description)
    }

    private class TestWidgetProviderInfo(component: ComponentName) : AppWidgetProviderInfo() {
        init {
            provider = component
        }
    }

    @Test
    fun rebindOrRestoreWidget_whenExistingIdStillValid_returnsExistingId() {
        val manager = DrawerWidgetHostManager(context)
        val providerComponent = mockk<ComponentName> {
            every { packageName } returns "com.test.app"
            every { className } returns "com.test.app.MyWidget"
        }
        val mockInfo = TestWidgetProviderInfo(providerComponent)
        every { appWidgetManager.getAppWidgetInfo(99) } returns mockInfo

        val resultId = manager.rebindOrRestoreWidget(
            packageName = "com.test.app",
            providerClassName = "com.test.app.MyWidget",
            existingAppWidgetId = 99
        )

        assertEquals(99, resultId)
    }

    @Test
    fun rebindOrRestoreWidget_whenExistingIdInvalid_allocatesAndBindsNewId() {
        every { anyConstructed<DrawerAppWidgetHost>().allocateAppWidgetId() } returns 105
        val manager = DrawerWidgetHostManager(context)
        val providerComponent = mockk<ComponentName> {
            every { packageName } returns "com.test.app"
            every { className } returns "com.test.app.MyWidget"
        }
        val mockInfo = TestWidgetProviderInfo(providerComponent)
        every { appWidgetManager.getAppWidgetInfo(99) } returns null
        every { appWidgetManager.installedProviders } returns listOf(mockInfo)
        every { appWidgetManager.bindAppWidgetIdIfAllowed(105, isNull(), providerComponent, any()) } returns true

        val resultId = manager.rebindOrRestoreWidget(
            packageName = "com.test.app",
            providerClassName = "com.test.app.MyWidget",
            existingAppWidgetId = 99
        )

        assertEquals(105, resultId)
    }

    @Test
    fun isHostableWidgetProvider_filtersOemRestrictedAndNonHomeWidgets() {
        val manager = DrawerWidgetHostManager(context)

        val miuiWidget = TestWidgetProviderInfo(
            mockk { every { packageName } returns "com.miui.home" }
        )
        val systemUiWidget = TestWidgetProviderInfo(
            mockk { every { packageName } returns "com.android.systemui" }
        )
        val keyguardOnlyWidget = TestWidgetProviderInfo(
            mockk { every { packageName } returns "com.example.clock" }
        ).apply {
            widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
        }
        val regularWidget = TestWidgetProviderInfo(
            mockk { every { packageName } returns "com.example.weather" }
        ).apply {
            widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        }

        assertFalse(manager.isHostableWidgetProvider(miuiWidget))
        assertFalse(manager.isHostableWidgetProvider(systemUiWidget))
        assertFalse(manager.isHostableWidgetProvider(keyguardOnlyWidget))
        assertTrue(manager.isHostableWidgetProvider(regularWidget))
    }

    @Test
    fun isHostableWidgetProvider_filtersSelfPackage() {
        val manager = DrawerWidgetHostManager(context)
        val selfWidget = TestWidgetProviderInfo(
            mockk { every { packageName } returns "com.urunkarpm.drawer" }
        )
        assertFalse(manager.isHostableWidgetProvider(selfWidget))
    }

    @Test
    fun getOrCreateView_doesNotCacheUnboundViewWhenInfoIsNull() {
        val firstView = mockk<AppWidgetHostView>(relaxed = true) {
            every { this@mockk.context } returns this@DrawerWidgetHostManagerTest.context
            every { appWidgetInfo } returns null
            every { parent } returns null
            every { childCount } returns 1
        }
        val secondView = mockk<AppWidgetHostView>(relaxed = true) {
            every { this@mockk.context } returns this@DrawerWidgetHostManagerTest.context
            every { appWidgetInfo } returns TestWidgetProviderInfo(
                mockk { every { packageName } returns "com.example.weather" }
            )
            every { parent } returns null
            every { childCount } returns 1
        }
        every { anyConstructed<DrawerAppWidgetHost>().createView(any(), 77, isNull()) } returns firstView
        every { anyConstructed<DrawerAppWidgetHost>().createView(any(), 77, match { it != null }) } returns secondView

        val manager = DrawerWidgetHostManager(context)

        every { appWidgetManager.getAppWidgetInfo(77) } returns null
        val unboundResult = manager.getOrCreateView(context, 77)
        assertEquals(firstView, unboundResult)

        val validInfo = TestWidgetProviderInfo(
            mockk { every { packageName } returns "com.example.weather" }
        )
        every { appWidgetManager.getAppWidgetInfo(77) } returns validInfo
        val boundResult = manager.getOrCreateView(context, 77)
        assertEquals(secondView, boundResult)

        // Third call with valid info should reuse cached secondView
        val cachedResult = manager.getOrCreateView(context, 77)
        assertEquals(secondView, cachedResult)
        verify(exactly = 1) { anyConstructed<DrawerAppWidgetHost>().createView(context, 77, validInfo) }
    }
}
