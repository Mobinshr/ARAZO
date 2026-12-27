package com.mobinsharifi.arazo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest : BrowserInstrumentedTestBase() {
    private val context by lazy { ApplicationProvider.getApplicationContext<Context>() }
    private val sessionStore by lazy { BrowserSessionStore(context) }
    private val uiStore by lazy { BrowserUiSettingsStore(context) }
    private val browserStorage by lazy { BrowserStorage(context) }

    @Before
    fun resetBrowserState() {
        sessionStore.clear()
        uiStore.saveJson("{}")
        browserStorage.setSearchEngine(BrowserSearchEngine.GOOGLE)
    }

    @After
    fun clearBrowserState() {
        sessionStore.clear()
        uiStore.saveJson("{}")
        browserStorage.setSearchEngine(BrowserSearchEngine.GOOGLE)
    }

    @Test
    fun launchesResponsiveHtmlChromeAboveNativeWebView() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val snapshot = scenario.awaitChromeSnapshot()
            assertTrue(snapshot.optBoolean("ready"))
            assertEquals(1, snapshot.tabsCount())
            assertEquals("dark", snapshot.getJSONObject("settings").getString("theme"))
            assertTrue(snapshot.optBoolean("hasSettingsUi"))
            assertTrue(snapshot.optBoolean("hasFourDotMenu"))
            assertFalse(snapshot.optBoolean("settingsOpen"))
            assertTrue(snapshot.optBoolean("animationsDisabled"))
            assertTrue(snapshot.optBoolean("hasAddressInput"))
            assertTrue(snapshot.optBoolean("hasTabControls"))
            assertTrue(snapshot.getJSONObject("viewport").getDouble("width") > 0.0)
            assertTrue(snapshot.getJSONObject("viewport").getDouble("height") > 0.0)

            scenario.runOnMainActivity { activity ->
                val root = activity.findViewById<ViewGroup>(R.id.browser_content)
                val chrome = activity.findViewById<BrowserChromeWebView>(R.id.browser_chrome)
                assertTrue("The HTML home must receive taps while the site WebView is hidden", chrome.overlayVisible)
                assertNotNull(root)
                assertNotNull(chrome)
                assertTrue(chrome.settings.javaScriptEnabled)
                assertFalse(chrome.settings.domStorageEnabled)
                assertTrue(chrome.settings.blockNetworkLoads)
                assertTrue("Native browser WebView should be layered beneath HTML chrome", root.childCount >= 2)
                assertTrue(root.indexOfChild(chrome) > 0)
                assertEquals(ViewGroup.LayoutParams.MATCH_PARENT, root.layoutParams.width)
            }
        }
    }

    @Test
    fun settingsPanelOpensAndPersistsThemeAndSearchEngineAcrossRecreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val initial = scenario.awaitChromeSnapshot()
            assertTrue(initial.optBoolean("hasSettingsUi"))
            assertTrue(initial.optBoolean("hasAddressInput"))

            scenario.clickChrome("btnMore")
            assertTrue(scenario.awaitChromeSnapshot { it.optBoolean("moreOpen") }.optBoolean("moreOpen"))
            scenario.clickChrome("btnSettings")
            val opened = scenario.awaitChromeSnapshot { it.optBoolean("settingsOpen") }
            assertTrue(opened.optBoolean("settingsOpen"))

            scenario.evaluateChrome("var e=document.querySelector('#settingTheme');e.value='light';e.dispatchEvent(new Event('change',{bubbles:true}));'theme'")
            val themeChanged = scenario.awaitChromeSnapshot {
                it.getJSONObject("settings").optString("theme") == "light"
            }
            assertEquals("light", themeChanged.getJSONObject("settings").getString("theme"))

            scenario.evaluateChrome("var e=document.querySelector('#settingSearchEngine');e.value='bing';e.dispatchEvent(new Event('change',{bubbles:true}));'search'")
            val searchChanged = scenario.awaitChromeSnapshot {
                it.getJSONObject("settings").optString("searchEngine") == "bing"
            }
            assertEquals("bing", searchChanged.getJSONObject("settings").getString("searchEngine"))

            scenario.clickChrome("settingsDone")
            scenario.recreate()
            val restored = scenario.awaitChromeSnapshot()
            assertEquals("light", restored.getJSONObject("settings").getString("theme"))
            assertEquals("bing", restored.getJSONObject("settings").getString("searchEngine"))
            assertFalse(restored.optBoolean("settingsOpen"))
        }
    }

    @Test
    fun tabCreationAndSelectionUseNativeBrowserSessions() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val initial = scenario.awaitChromeSnapshot()
            val originalId = initial.getLong("activeId")

            scenario.clickChrome("btnMore")
            scenario.clickChrome("btnToolbox")
            scenario.clickChrome("btnNewTab")
            val second = scenario.awaitTabCount(2)
            val secondId = second.getLong("activeId")
            assertTrue(secondId != originalId)

            scenario.clickChrome("btnTabCount")
            assertTrue(scenario.awaitChromeSnapshot { it.optBoolean("tabsOpen") }.optBoolean("tabsOpen"))
            scenario.evaluateChrome("var item=document.querySelector('.tab-item'); if(item){item.click();} 'selected'")
            val selected = scenario.awaitChromeSnapshot {
                it.optLong("activeId") == originalId && !it.optBoolean("tabsOpen")
            }
            assertEquals(originalId, selected.getLong("activeId"))
            assertEquals(2, selected.tabsCount())
        }
    }


    @Test
    fun huaweiStyleSearchEditorDoesNotShowHistorySuggestions() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val home = scenario.awaitChromeSnapshot()
            assertTrue(home.optBoolean("hasGoogleHomeLogo"))
            assertTrue(home.optBoolean("hasHuaweiMenu"))
            assertEquals(0, home.optInt("homeShortcutCount"))
            assertFalse(home.optBoolean("hasSearchSuggestions"))

            scenario.clickChrome("homeSearchInput")
            val editor = scenario.awaitChromeSnapshot { it.optBoolean("searchMode") }
            assertTrue(editor.optBoolean("searchMode"))
            assertFalse(editor.optBoolean("hasSearchSuggestions"))

            scenario.evaluateChrome("window.handleAndroidBack && window.handleAndroidBack(); 'closed'")
            val restored = scenario.awaitChromeSnapshot { !it.optBoolean("searchMode") }
            assertFalse(restored.optBoolean("searchMode"))

            scenario.clickChrome("btnMore")
            val menu = scenario.awaitChromeSnapshot { it.optBoolean("moreOpen") }
            assertTrue(menu.optBoolean("moreOpen"))
            assertTrue(menu.optBoolean("hasHuaweiMenu"))
            assertTrue(menu.optInt("menuActionCount") >= 10)
        }
    }

    @Test
    fun homepageKeepsCoreBrowserControlsWithoutEmbeddedSettings() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val initial = scenario.awaitChromeSnapshot()
            assertTrue(initial.optBoolean("homeVisible"))
            assertTrue(initial.optBoolean("hasSettingsUi"))
            assertTrue(initial.optBoolean("hasFourDotMenu"))
            assertTrue(initial.optBoolean("hasHomeSearch"))
            assertEquals(0, initial.optInt("homeShortcutCount"))
            assertTrue(initial.optBoolean("hasGoogleHomeLogo"))
            assertTrue(initial.optBoolean("hasHuaweiMenu"))
            assertFalse(initial.optBoolean("hasSearchSuggestions"))
            assertTrue(initial.optBoolean("hasAddressInput"))
            assertTrue(initial.optBoolean("hasTabControls"))
            assertEquals("google", initial.getJSONObject("settings").getString("searchEngine"))

            scenario.clickChrome("btnMore")
            scenario.clickChrome("btnHome")
            val home = scenario.awaitChromeSnapshot { it.optBoolean("homeVisible") }
            assertTrue(home.optBoolean("homeVisible"))
            scenario.runOnMainActivity { activity ->
                val chrome = activity.findViewById<BrowserChromeWebView>(R.id.browser_chrome)
                assertTrue("Home controls must remain interactive above the hidden native page", chrome.overlayVisible)
            }
        }
    }
    @Test
    fun customBrowserIconsRenderAtTheirRequestedDpSizeWithoutClipping() {
        val density = context.resources.displayMetrics.density
        val viewSize = (48f * density).toInt().coerceAtLeast(48)
        val iconNames = listOf(
            "back", "forward", "chevron", "home", "bookmark", "tabs",
            "update", "refresh", "search", "more", "plus", "history",
            "desktop", "clear", "info", "download", "settings", "close"
        )

        iconNames.forEach { name ->
            val icon = BrowserIconView(context, name, Color.WHITE, 20f)
            icon.measure(
                View.MeasureSpec.makeMeasureSpec(viewSize, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(viewSize, View.MeasureSpec.EXACTLY)
            )
            icon.layout(0, 0, viewSize, viewSize)
            val bitmap = Bitmap.createBitmap(viewSize, viewSize, Bitmap.Config.ARGB_8888)
            icon.draw(Canvas(bitmap))

            var minX = viewSize
            var maxX = -1
            var minY = viewSize
            var maxY = -1
            for (y in 0 until viewSize) {
                for (x in 0 until viewSize) {
                    if (Color.alpha(bitmap.getPixel(x, y)) > 0) {
                        minX = minOf(minX, x)
                        maxX = maxOf(maxX, x)
                        minY = minOf(minY, y)
                        maxY = maxOf(maxY, y)
                    }
                }
            }
            assertTrue("$name icon should render visible pixels", maxX >= minX && maxY >= minY)
            assertTrue("$name icon must not touch or cross the view edge", minX > 0 && minY > 0 && maxX < viewSize - 1 && maxY < viewSize - 1)
            if (name == "tabs" || name == "settings" || name == "more") {
                assertTrue(
                    "$name icon should occupy its intended dp-sized footprint",
                    maxX - minX + 1 >= (10f * density).toInt()
                )
            }
            bitmap.recycle()
        }
    }

    @Test
    fun nativeFaviconsAreUsedInTabRowsAndHomeShortcutsWhenAvailable() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitChromeSnapshot()
            val rendered = scenario.evaluateChrome(
                "(()=>{const image='data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR4nGP4////fwAJ+wP9KobjigAAAABJRU5ErkJggg==';" +
                    "window.arazoNativeState({tabs:[{id:1,title:'GitHub',url:'https://github.com',isHome:false,favicon:'G',faviconDataUrl:image}]," +
                    "activeId:1,canGoBack:false,canGoForward:false,isBookmarked:false," +
                    "homeShortcuts:[{title:'GitHub',url:'https://github.com',faviconDataUrl:image}]});" +
                    "return !!document.querySelector('.tab-item-favicon img')&&!!document.querySelector('.home-shortcut-icon img');})()"
            )
            assertEquals(true, rendered)
            val snapshot = scenario.awaitChromeSnapshot { it.optInt("homeShortcutFaviconCount") == 1 }
            assertEquals(1, snapshot.optInt("homeShortcutFaviconCount"))
            assertEquals(1, snapshot.optInt("tabFaviconCount"))
        }
    }

    @Test
    fun huaweiMenuMatchesReferenceGeometryAndKeepsToolboxWithToggleSection() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitChromeSnapshot()
            scenario.clickChrome("btnMore")
            val layoutMatches = scenario.evaluateChrome(
                "(()=>{const panel=document.querySelector('#morePanel');" +
                    "const style=getComputedStyle(panel);" +
                    "const toolbox=document.querySelector('#btnToolbox').closest('.menu-section');" +
                    "const scrollRule=Array.from(document.styleSheets).some(sheet=>" +
                    "Array.from(sheet.cssRules).some(rule=>rule.selectorText==='.more-panel::-webkit-scrollbar'&&rule.style.display==='none'));" +
                    "return style.bottom==='58px'&&style.paddingTop==='0px'&&" +
                    "parseFloat(style.width)<=248.5&&getComputedStyle(document.querySelector('.menu-row')).height==='43px'&&" +
                    "toolbox.nextElementSibling.classList.contains('menu-toggles')&&scrollRule;})()"
            )
            assertEquals(true, layoutMatches)
        }
    }

    @Test
    fun settingsUseFlatRowsAndRemoveBrandAndHelperCopy() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitChromeSnapshot()
            scenario.clickChrome("btnMore")
            scenario.clickChrome("btnSettings")
            scenario.awaitChromeSnapshot { it.optBoolean("settingsOpen") }
            val flatSettings = scenario.evaluateChrome(
                "(()=>{const modal=document.querySelector('.settings-modal');" +
                    "const groups=[...document.querySelectorAll('.settings-group')];" +
                    "const rows=[...document.querySelectorAll('.settings-row')];" +
                    "return !!modal&&!document.querySelector('.settings-head-copy')&&" +
                    "document.querySelectorAll('.settings-label small,.settings-field small').length===0&&" +
                    "groups.length===3&&groups.every(g=>getComputedStyle(g).borderTopWidth==='0px'&&getComputedStyle(g).backgroundColor==='rgba(0, 0, 0, 0)')&&" +
                    "rows.length>0&&getComputedStyle(rows[0]).borderBottomWidth==='1px';})()"
            )
            assertEquals(true, flatSettings)
        }
    }

    @Test
    fun activeNightAndDesktopSwitchThumbsAreBlue() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitChromeSnapshot()
            val blueThumbs = scenario.evaluateChrome(
                "(()=>{['btnTheme','btnDesktop'].forEach(id=>document.getElementById(id).setAttribute('aria-pressed','true'));" +
                    "const color=id=>getComputedStyle(document.querySelector('#'+id+' .menu-switch'),'::after').backgroundColor;" +
                    "return color('btnTheme')==='rgb(66, 133, 244)'&&color('btnDesktop')==='rgb(66, 133, 244)';})()"
            )
            assertEquals(true, blueThumbs)
        }
    }

    @Test
    fun updateDialogContentHasNoNestedCards() {
        val update = AppUpdate(
            version = "3.0.5",
            versionCode = 3000005L,
            notes = "- بهبود رابط\n- اصلاحات پایداری",
            assetName = "ARAZO-3.0.5.apk",
            assetUrl = "https://github.com/Mobinshr/ARAZO/releases/download/v3.0.5/ARAZO-3.0.5.apk",
            sha256 = "0".repeat(64)
        )
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.runOnMainActivity { activity ->
                val content = activity.buildUpdateDialogContent(update)
                assertEquals("arazo-flat-update-content", content.tag)
                fun assertNoNestedCardBackground(view: View) {
                    if (view.tag != "arazo-update-divider") {
                        assertEquals("Nested update cards must not have their own backgrounds", null, view.background)
                    }
                    if (view is ViewGroup) {
                        for (index in 0 until view.childCount) {
                            assertNoNestedCardBackground(view.getChildAt(index))
                        }
                    }
                }
                assertNoNestedCardBackground(content)
            }
        }
    }

    @Test
    fun disabledTabCounterRemainsHiddenAfterAllHuaweiChromeStylesApply() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.awaitChromeSnapshot()
            val display = scenario.evaluateChrome(
                "(()=>{const button=document.querySelector('#btnTabCount');button.classList.add('counter-hidden');" +
                    "return getComputedStyle(button.querySelector('.tab-count-num')).display;})()"
            )
            assertEquals("none", display)
        }
    }

}
