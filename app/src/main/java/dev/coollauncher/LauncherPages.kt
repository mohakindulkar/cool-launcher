package dev.coollauncher

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.coollauncher.data.SwipeSlot
import dev.coollauncher.edge.EdgeLog
import dev.coollauncher.edge.GameMode
import dev.coollauncher.system.PhoneState
import dev.coollauncher.system.Place
import dev.coollauncher.system.VaultLock
import dev.coollauncher.ui.drawer.AppPickerDialog
import dev.coollauncher.ui.drawer.HiddenAppsSheet
import dev.coollauncher.ui.drawer.MoveToGroupDialog
import dev.coollauncher.ui.drawer.RenameGroupDialog
import dev.coollauncher.ui.settings.GameAppsSheet
import dev.coollauncher.ui.settings.LostHomeDialog
import dev.coollauncher.ui.settings.Need
import dev.coollauncher.ui.settings.PermissionsSheet
import dev.coollauncher.ui.settings.PlacePickerDialog
import dev.coollauncher.ui.settings.PurgeRulesSheet
import dev.coollauncher.ui.settings.RestoreDialog
import dev.coollauncher.ui.settings.SettingsScreen
import dev.coollauncher.ui.settings.SettingsState
import dev.coollauncher.ui.settings.UnusedAppsSheet
import dev.coollauncher.ui.settings.permissionItems
import dev.coollauncher.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsPage(ui: LauncherUi, phone: State<PhoneState>) {
    AnimatedVisibility(
        ui.settingsOpen,
        enter = fadeIn(tween(140)) + slideInVertically(tween(220)) { it / 10 },
        exit = fadeOut(tween(130)) + slideOutVertically(tween(160)) { it / 12 },
    ) {
        val vm = ui.vm
        val context = LocalContext.current
        val shizuku by vm.shizuku.collectAsStateWithLifecycle()
        val isDefaultHome by vm.isDefaultHome.collectAsStateWithLifecycle()
        val mediaAccess by vm.mediaAccess.collectAsStateWithLifecycle()
        val mic by vm.mic.collectAsStateWithLifecycle()
        val hidden by vm.hiddenApps.collectAsStateWithLifecycle()
        val food = vm.prefs.foodApp.now()
        SettingsScreen(
            prefs = vm.prefs,
            state = SettingsState(
                isDefaultHome = isDefaultHome, mediaAccess = mediaAccess, mic = mic, contacts = ui.contactsOn,
                edgeAllowed = vm.edgeService.collectAsStateWithLifecycle().value,
                shizuku = shizuku,
                hiddenCount = hidden.size,
                swipeApps = vm.swipeApps.collectAsStateWithLifecycle().value,
                weatherPlace = Place.decode(vm.prefs.weatherPlace.now())?.name.orEmpty(),
                foodApp = remember(food, hidden) { vm.app(food)?.label.orEmpty() },
                vaultLockable = remember { VaultLock.available(context) },
                phone = phone.value,
                version = Updater.currentVersion, update = vm.update.collectAsStateWithLifecycle().value,
                missingPermissions = remember(isDefaultHome, shizuku, mediaAccess, mic) {
                    permissionItems(context, isDefaultHome, shizuku, ui).count { !it.granted && it.need != Need.Optional }
                },
                edgeLog = remember(ui.logTick) { EdgeLog.read(context) },
            ),
            actions = ui,
            onDismiss = { ui.settingsOpen = false },
        )
    }
}

@Composable
internal fun OpenSheet(ui: LauncherUi) {
    val sheet = ui.sheet ?: return
    val vm = ui.vm
    val prefs = vm.prefs
    val context = LocalContext.current
    val close = { ui.sheet = null }
    val visible by vm.visibleApps.collectAsStateWithLifecycle()
    val hidden by vm.hiddenApps.collectAsStateWithLifecycle()
    // Lists in settings would give the Vault away, so its apps stay out of them while it's locked.
    val listed = if (prefs.vaultLock.now()) visible else visible + hidden
    when (sheet) {
        Sheet.Permissions -> PermissionsSheet(vm.isDefaultHome.collectAsStateWithLifecycle().value, vm.shizuku.collectAsStateWithLifecycle().value, ui, close)
        Sheet.LostHome -> LostHomeDialog(onSet = { close(); ui.makeDefault() }, onDismiss = { prefs.homeDeclined.set(true); close() })
        Sheet.Vault -> HiddenAppsSheet(hidden, onLaunch = { close(); ui.launch(it, null) }, onUnhide = vm::unhide, onDismiss = close)
        Sheet.WeatherPlace -> PlacePickerDialog(
            current = Place.decode(prefs.weatherPlace.now())?.name.orEmpty(),
            onPick = { prefs.weatherPlace.set(it.encode()) }, onClear = { prefs.weatherPlace.set("") }, onDismiss = close,
        )
        Sheet.Games -> {
            // Null until every app has been asked, so the list opens once, already in order.
            val tagged by produceState<Set<String>?>(null, listed) {
                value = withContext(Dispatchers.IO) { listed.map { it.packageName }.filterTo(HashSet()) { GameMode.isGame(context, it) } }
            }
            tagged?.let { GameAppsSheet(listed, games = it - prefs.gameOff.now() + prefs.gameOn.now(), onGame = prefs::setGame, onDismiss = close) }
        }
        Sheet.PurgeRules -> PurgeRulesSheet(listed, keep = prefs.purgeKeep.now(), force = prefs.purgeForce.now(), onRule = prefs::setPurgeRule, onDismiss = close)
        Sheet.Food -> AppPickerDialog(
            title = "Where do you order from?", apps = visible,
            onPick = { prefs.foodApp.set(it.packageName); if (!ui.settingsOpen) ui.launch(it, null) }, onDismiss = close,
        )
        is Sheet.Unused -> {
            // Rows leave as their apps do.
            val apps = visible.filter { it.packageName in sheet.last }
            if (apps.isEmpty()) LaunchedEffect(Unit) { close() }
            else UnusedAppsSheet(apps, sheet.last, onUninstall = vm::uninstall, onDismiss = close)
        }
        is Sheet.Move -> MoveToGroupDialog(
            app = sheet.app, current = vm.groupNameOf(sheet.app),
            groups = vm.groups.collectAsStateWithLifecycle().value.map { it.name },
            onMove = { vm.moveToGroup(sheet.app, it) }, onDismiss = close,
        )
        is Sheet.Restore -> RestoreDialog(sheet.backup, onRestore = { close(); ui.restore(sheet.backup) }, onDismiss = close)
        is Sheet.Rename -> RenameGroupDialog(sheet.group, onRename = { vm.renameGroup(sheet.group, it) }, onDismiss = close)
        is Sheet.Swipe -> {
            val slot = sheet.slot
            AppPickerDialog(
                title = "Swipe ${if (slot.right) "right" else "left"}, ${slot.bandName.lowercase()} third",
                apps = visible,
                onPick = { prefs.setSwipePackage(slot, it.packageName) }, onDismiss = close,
                reset = when {
                    slot.name !in prefs.swipePackages.value -> null
                    slot == SwipeSlot.RightTop -> "Use Google feed"
                    slot == SwipeSlot.LeftTop -> "Use Stage Z-Tune"
                    else -> "Same as top"
                },
                onReset = { prefs.setSwipePackage(slot, null) },
            )
        }
    }
}
