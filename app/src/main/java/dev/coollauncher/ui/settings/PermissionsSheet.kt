package dev.coollauncher.ui.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.coollauncher.edge.ShizukuState
import dev.coollauncher.system.Permissions
import dev.coollauncher.system.SystemActions

enum class Need { Required, Recommended, Optional }

class PermissionItem(
    val title: String,
    val why: String,
    val need: Need,
    val granted: Boolean,
    val action: () -> Unit,
)

class PermissionCallbacks(
    val onSetDefaultHome: () -> Unit,
    val onRequestMic: () -> Unit,
    val onShizuku: () -> Unit,
    val onRequestLocation: () -> Unit = {},
)

/** Everything the launcher can use, checked live. */
fun permissionItems(context: Context, isDefaultHome: Boolean, shizuku: ShizukuState, cb: PermissionCallbacks): List<PermissionItem> = listOf(
    PermissionItem(
        "Default home app",
        "So the home button and home gesture open Cool Launcher.",
        Need.Required, isDefaultHome, cb.onSetDefaultHome,
    ),
    PermissionItem(
        "Accessibility: edge bar",
        "Draws the right-edge switcher over other apps and performs back, home and recents.",
        Need.Required, Permissions.edgeServiceOn(context),
    ) { Permissions.openAccessibility(context) },
    PermissionItem(
        "Notification access",
        "Lets the music panel show and control what's playing. Notifications aren't read.",
        Need.Recommended, SystemActions.hasMediaAccess(context),
    ) { SystemActions.openMediaAccessSettings(context) },
    PermissionItem(
        "Usage access",
        "Special app access. Lets the edge bar list your recent apps without Shizuku.",
        Need.Recommended, Permissions.hasUsageAccess(context),
    ) { Permissions.openUsageAccess(context) },
    PermissionItem(
        "Display over other apps",
        "Special app access for the switcher overlay. On some vivo builds this keeps the overlay from being blocked.",
        Need.Optional, Permissions.canDrawOverlays(context),
    ) { Permissions.openOverlay(context) },
    PermissionItem(
        "Modify system settings",
        "Special app access. Reserved for system tweaks from the switcher; nothing uses it yet.",
        Need.Optional, Permissions.canWriteSettings(context),
    ) { Permissions.openWriteSettings(context) },
    PermissionItem(
        "Shizuku",
        (context.getSharedPreferences("launcher", 0).getString("shizuku_error", null)
            ?.let { "Connected, but listing recent apps failed: $it" }
            ?: "Gives the switcher the system's exact Recents list, and lets back work along the whole edge strip instead of only its middle."),
        Need.Optional, shizuku == ShizukuState.Ready, cb.onShizuku,
    ),
    PermissionItem(
        "Approximate location",
        "Neon look: shows the weather under the greeting. Rounded to about 10 km and sent only to Open-Meteo.",
        Need.Optional, context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED,
        cb.onRequestLocation,
    ),
    PermissionItem(
        "Microphone",
        "Lets the music bars react to the phone's sound. Nothing is recorded.",
        Need.Optional, context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
        cb.onRequestMic,
    ),
    PermissionItem(
        "Install updates",
        "Lets Settings → Updates install new versions of the launcher.",
        Need.Optional, Permissions.canInstallUpdates(context),
    ) { Permissions.openInstallSources(context) },
)

@Composable
fun PermissionsSheet(isDefaultHome: Boolean, shizuku: ShizukuState, cb: PermissionCallbacks, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // Re-check every time we come back from a settings screen.
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val items = remember(lifecycle, isDefaultHome, shizuku) { permissionItems(context, isDefaultHome, shizuku, cb) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("Permissions", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            Text(
                "Android 13 and later block accessibility and notification access for apps installed from a file. " +
                    "If a switch is greyed out, open App info, tap ⋮ and choose Allow restricted settings, then try again.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            TextButton(onClick = { SystemActions.openOwnAppInfo(context) }, modifier = Modifier.padding(start = 12.dp)) {
                Text("Open App info")
            }
            TextButton(onClick = { Permissions.openSpecialAccess(context) }, modifier = Modifier.padding(start = 12.dp)) {
                Text("Open Special app access")
            }
            Spacer(Modifier.height(8.dp))
            items.forEach { item -> PermissionRow(item) }
        }
    }
}

@Composable
private fun PermissionRow(item: PermissionItem) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(10.dp).background(
                when {
                    item.granted -> cs.primary
                    item.need == Need.Required -> cs.tertiary
                    else -> cs.outline
                },
                MaterialTheme.shapes.extraSmall,
            ),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium)
            Text(
                (if (item.granted) "Allowed · " else when (item.need) {
                    Need.Required -> "Needed · "
                    Need.Recommended -> "Recommended · "
                    Need.Optional -> "Optional · "
                }) + item.why,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        if (!item.granted) {
            Spacer(Modifier.width(12.dp))
            FilledTonalButton(onClick = item.action) { Text("Allow") }
        }
    }
}
