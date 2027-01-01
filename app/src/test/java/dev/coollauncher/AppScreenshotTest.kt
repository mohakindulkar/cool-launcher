package dev.coollauncher

import android.os.Process
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import dev.coollauncher.data.AppGroups
import dev.coollauncher.data.AppShortcut
import dev.coollauncher.data.DrawerMode
import dev.coollauncher.data.Person
import dev.coollauncher.data.Prefs
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.media.AppId
import dev.coollauncher.ui.components.LocalShortcuts
import dev.coollauncher.ui.components.LocalWaiting
import dev.coollauncher.ui.components.ShortcutSource
import dev.coollauncher.ui.drawer.AppDrawer
import dev.coollauncher.ui.drawer.AppGroup
import dev.coollauncher.ui.drawer.DrawerActions
import dev.coollauncher.ui.drawer.HiddenAppsSheet
import dev.coollauncher.ui.neon.City
import dev.coollauncher.ui.neon.CitySpec
import dev.coollauncher.ui.neon.CityWeather
import dev.coollauncher.ui.neon.LocalNeon
import dev.coollauncher.ui.neon.SkyPhase
import dev.coollauncher.ui.settings.GameAppsSheet
import dev.coollauncher.ui.settings.PermissionsSheet
import dev.coollauncher.ui.settings.PurgeRulesSheet
import dev.coollauncher.ui.settings.SettingsActions
import dev.coollauncher.ui.settings.SettingsScreen
import dev.coollauncher.ui.settings.SettingsState
import dev.coollauncher.ui.settings.SettingsTab
import dev.coollauncher.ui.settings.UnusedAppsSheet
import dev.coollauncher.update.UpdateState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w393dp-h873dp-night-xxhdpi")
class AppScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val noActions = DrawerActions({ _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    private val sample = mapOf(
        AppGroups.CHAT to listOf("WhatsApp", "Messages", "Telegram", "Discord"),
        AppGroups.SOCIAL to listOf("Instagram", "Reddit"),
        AppGroups.MUSIC to listOf("Spotify", "YT Music", "Podcasts"),
        AppGroups.VIDEO to listOf("YouTube", "Netflix", "Prime Video", "JioHotstar"),
        AppGroups.GAMES to listOf("Stage Z-Tune", "Call of Duty", "BGMI", "Chess"),
        AppGroups.WORK to listOf("Gmail", "Calendar", "Drive", "Notion", "Claude", "Docs", "Sheets", "Slack", "Teams", "Keep", "Zoom"),
        AppGroups.MONEY to listOf("GPay", "PhonePe", "Groww"),
        AppGroups.SYSTEM to listOf("Settings", "Clock", "Files", "Calculator"),
    )

    @androidx.compose.runtime.Composable
    private fun Drawer(mode: DrawerMode) {
        val apps = sample.flatMap { (g, names) -> names.map { Fixtures.app(it, g) } }.sortedBy { it.label.lowercase() }
        AppDrawer(apps, sample.map { (g, names) -> AppGroup(g, names.sorted().map { Fixtures.app(it, g) }) }, mode, loading = false,
            favoriteKeys = emptySet(), actions = noActions, pinned = Fixtures.homeApps)
    }

    @Test fun drawerGroups() = compose.shoot("drawer_groups") {
        // Home paints this picture; the drawer borrows it.
        City.cached = City.paint(
            LocalContext.current,
            CitySpec(1179, 2619, 1000, 3f, 46, SkyPhase.Night, CityWeather.Clear, LocalNeon.current),
        )
        Drawer(DrawerMode.Signs)
    }
    @Test fun drawerCards() = compose.shoot("drawer_cards") {
        City.cached = City.paint(LocalContext.current, CitySpec(1179, 2619, 1000, 3f, 46, SkyPhase.Night, CityWeather.Clear, LocalNeon.current))
        Drawer(DrawerMode.Cards)
    }
    @Test fun drawerCardsOwnIcons() = compose.shoot("drawer_cards_native", glyphs = false) { Drawer(DrawerMode.Cards) }
    /** Tap a card's sign: the whole group opens over it, and Back puts it away again. */
    @Test fun drawerCardOpens() {
        compose.shoot("drawer_card_open") { CompositionLocalProvider(LocalWaiting provides ids("WhatsApp", "Zoom")) { Drawer(DrawerMode.Cards) } }
        compose.onNodeWithText("Zoom").assertDoesNotExist()
        compose.onNodeWithText("Work").performClick()
        compose.mainClock.advanceTimeBy(80)
        compose.onRoot().captureRoboImage("$SHOTS/drawer_card_opening.png")
        compose.mainClock.advanceTimeBy(900)
        compose.onRoot().captureRoboImage("$SHOTS/drawer_card_open.png")
        compose.onNodeWithText("Zoom").assertExists()
        compose.onNodeWithContentDescription("Close").performClick()
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Zoom").assertDoesNotExist()
    }
    @org.junit.After fun dropCity() { City.cached = null }
    @Test fun drawerAtoZ() = compose.shoot("drawer_az", glyphs = false) { Drawer(DrawerMode.AtoZ) }
    @Test fun drawerSearch() {
        compose.shoot("drawer_search") { Drawer(DrawerMode.Signs) }
        compose.onNode(hasSetTextAction()).performTextInput("ca")
        compose.mainClock.advanceTimeBy(800)
        compose.onRoot().captureRoboImage("$SHOTS/drawer_search.png")
        compose.onNodeWithText("Calendar").assertExists()
        compose.onNodeWithText("WhatsApp").assertDoesNotExist()
    }

    @Test fun drawerUnfold() {
        compose.shoot("drawer_unfold") { Drawer(DrawerMode.Signs) }
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(26)
        compose.mainClock.advanceTimeBy(600)
        compose.onNodeWithText("Zoom").assertDoesNotExist()
        compose.onNodeWithText("Show all").performClick()
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithText("Fold").assertExists()
        compose.onRoot().captureRoboImage("$SHOTS/drawer_unfold.png")
    }

    /** Sheets and dialogs live in their own window, so capture that one. */
    private fun dialog(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.shoot(name) { Drawer(DrawerMode.Signs); content() }
        val roots = compose.onAllNodes(isRoot())
        roots[roots.fetchSemanticsNodes().size - 1].captureRoboImage("$SHOTS/$name.png")
    }
    @Test fun permissions() = dialog("sheet_permissions") {
        PermissionsSheet(false, ShizukuState.NeedsPermission, NoActions, {})
    }
    @Test fun lostHome() = dialog("dialog_lost_home") { dev.coollauncher.ui.settings.LostHomeDialog({}, {}) }
    @Test fun vault() = dialog("sheet_vault") { HiddenAppsSheet(listOf("Tinder", "Chrome").map { Fixtures.app(it) }, {}, {}, {}) }
    // Dialogs with a text field can't be rendered here: Robolectric never settles on them, stock ones included.
    @Test fun purgeRules() = dialog("sheet_purge") { PurgeRulesSheet(sample.values.flatten().take(9).map { Fixtures.app(it) }, setOf("pkg.WhatsApp"), setOf("pkg.Reddit"), { _, _ -> }, {}) }

    @Test fun unusedApps() = dialog("sheet_unused") { UnusedAppsSheet(listOf("Tinder", "Podcasts", "Chrome").map { Fixtures.app(it) }, mapOf("pkg.Tinder" to System.currentTimeMillis() - 41 * 86_400_000L, "pkg.Chrome" to System.currentTimeMillis() - 130 * 86_400_000L), {}, {}) }
    @Test fun gameApps() = dialog("sheet_games") { GameAppsSheet(sample.values.flatten().take(9).map { Fixtures.app(it) }, setOf("pkg.Reddit", "pkg.Spotify"), { _, _ -> }, {}) }

    private object NoActions : SettingsActions
    private fun settings(tab: SettingsTab, name: String) = compose.shoot(name) {
        SettingsScreen(
            Prefs(LocalContext.current),
            SettingsState(mic = false, hiddenCount = 3, swipeApps = mapOf(SwipeSlot.LeftTop to Fixtures.app("Stage Z-Tune"), SwipeSlot.LeftMiddle to Fixtures.app("Call of Duty"), SwipeSlot.RightMiddle to Fixtures.app("Spotify"), SwipeSlot.RightBottom to Fixtures.app("WhatsApp")),
                version = "0.7.0", update = UpdateState.UpToDate, weatherPlace = "Downtown", missingPermissions = 1),
            NoActions,
            onDismiss = {}, startTab = tab,
        )
    }
    @Test fun settingsLook() = settings(SettingsTab.Look, "settings_look")
    @Test fun settingsApps() = settings(SettingsTab.Apps, "settings_apps")
    @Test fun settingsEdge() = settings(SettingsTab.Edge, "settings_edge")
    @Test fun settingsScreen() = settings(SettingsTab.Screen, "settings_screen")
    @Test fun settingsSystem() = settings(SettingsTab.System, "settings_system")

    private fun ids(vararg names: String) = names.map { AppId("pkg.$it", Process.myUserHandle()) }.toSet()
    private val source = ShortcutSource({ app ->
        if (app.label == "WhatsApp") listOf("Camera", "New chat", "Asha").map { AppShortcut(it, Fixtures.nativeIcon(it).asImageBitmap()) } else emptyList()
    })

    /** WhatsApp, Gmail and a folded Zoom are waiting; holding WhatsApp shows its own shortcuts first. */
    @Test fun dotsAndShortcuts() {
        compose.shoot("drawer_dots") {
            CompositionLocalProvider(
                LocalWaiting provides ids("WhatsApp", "Gmail", "Zoom"),
                LocalShortcuts provides source,
            ) { Drawer(DrawerMode.Signs) }
        }
        compose.onAllNodesWithText("WhatsApp")[0].performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(900)
        compose.onAllNodes(isRoot())[0].performTouchInput { up() }
        compose.mainClock.advanceTimeBy(900)
        compose.onNodeWithText("New chat").assertExists()
        compose.onNodeWithText("Hide app").assertExists()
        compose.onAllNodes(isRoot()).let { it[it.fetchSemanticsNodes().size - 1] }.captureRoboImage("$SHOTS/menu_shortcuts.png")
    }

    @Test fun searchEverything() {
        var copied = ""; var called = ""; var web = ""
        val actions = DrawerActions({ _, _ -> }, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, onSearchWeb = { web = it }, onCopy = { copied = it },
            people = { if (it.startsWith("ca")) listOf(Person("Cara Lin", "98765 43210"), Person("Office Cab", "080 1234")) else emptyList() },
            onCall = { called = it.name }, onOfferContacts = null)
        compose.shoot("search_people") { AppDrawer(sample.flatMap { (g, n) -> n.map { Fixtures.app(it, g) } }, emptyList(), DrawerMode.Signs, false, emptySet(), actions) }
        val field = compose.onNode(hasSetTextAction())
        fun type(t: String) { field.performTextReplacement(t); compose.mainClock.advanceTimeBy(1000); compose.waitForIdle(); compose.mainClock.advanceTimeBy(500) }
        type("ca")
        compose.onRoot().captureRoboImage("$SHOTS/search_people.png")
        compose.onNodeWithText("Cara Lin").performClick()
        compose.onNodeWithText("Search the web").performClick()
        assert(called == "Cara Lin" && web == "ca") { "$called / $web" }
        type("18% of 2400")
        compose.onRoot().captureRoboImage("$SHOTS/search_sum.png")
        compose.onNodeWithText("= 432").performClick()
        assert(copied == "432") { copied }
    }

    @Test fun homeWaiting() {
        var opened = false
        val many = listOf("WhatsApp", "Gmail", "Instagram", "GPay", "Slack", "Reddit").map { Fixtures.app(it) }
        compose.shoot("home_waiting") { Fixtures.Home(waiting = many, onNotifications = { opened = true }) }
        compose.onNodeWithContentDescription("Waiting: WhatsApp", substring = true).performClick()
        assert(opened)
    }
}
