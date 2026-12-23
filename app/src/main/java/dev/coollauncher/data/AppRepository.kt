package dev.coollauncher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Telephony
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import dev.coollauncher.ui.neon.Glyphs
import java.util.concurrent.ConcurrentHashMap

data class AppInfo(
    val key: String,
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    /** The icon exactly as the app ships it, in the system's icon shape. */
    val native: ImageBitmap,
    /** The icon as a one-colour sign, made while loading so scrolling never waits for it. */
    val glyph: ImageBitmap,
    /** Group picked automatically; the user can override it. */
    val autoGroup: String = AppGroups.OTHER,
) {
    val packageName: String get() = component.packageName
}

/** One of an app's own shortcuts, like "New chat". */
class AppShortcut(val label: String, val icon: ImageBitmap?, internal val info: android.content.pm.ShortcutInfo? = null)

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val cache = ConcurrentHashMap<String, AppInfo>()

    suspend fun loadAll(): List<AppInfo> = withContext(Dispatchers.Default) {
        val found = launcherApps.profiles.flatMap { user ->
            launcherApps.getActivityList(null, user).filter { it.componentName.packageName != context.packageName }.map { keyOf(it.componentName, user) to it }
        }
        // Drawing icons is most of the work; three at a time leaves cores for the UI.
        val result = found.chunked((found.size / 3 + 1)).map { part ->
            async { part.map { (key, info) -> cache.getOrPut(key) { toAppInfo(info, key) } } }
        }.awaitAll().flatten()
        val live = result.mapTo(HashSet()) { it.key }
        cache.keys.retainAll(live)
        result.sortedBy { it.label.lowercase() }
    }

    fun invalidate(packageName: String) {
        cache.keys.removeAll { it.startsWith("$packageName/") }
    }

    fun registerChanges(onChange: (String) -> Unit): LauncherApps.Callback {
        val cb = object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String, u: UserHandle) = onChange(p)
            override fun onPackageAdded(p: String, u: UserHandle) = onChange(p)
            override fun onPackageChanged(p: String, u: UserHandle) = onChange(p)
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = p.forEach(onChange)
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = p.forEach(onChange)
        }
        launcherApps.registerCallback(cb, Handler(Looper.getMainLooper()))
        return cb
    }

    fun unregister(cb: LauncherApps.Callback) = launcherApps.unregisterCallback(cb)

    fun launch(app: AppInfo, bounds: android.graphics.Rect?, options: android.os.Bundle?) {
        runCatching { launcherApps.startMainActivity(app.component, app.user, bounds, options) }
    }

    /** Up to four, the app's own order. Android only tells the default home app. */
    suspend fun shortcuts(app: AppInfo): List<AppShortcut> = withContext(Dispatchers.IO) {
        runCatching {
            if (!launcherApps.hasShortcutHostPermission()) return@runCatching emptyList()
            val ask = LauncherApps.ShortcutQuery().setPackage(app.packageName)
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC)
            launcherApps.getShortcuts(ask, app.user).orEmpty()
                .filter { it.isEnabled && (it.activity == null || it.activity == app.component) }
                .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
                .take(4)
                .map { s ->
                    val icon = runCatching { launcherApps.getShortcutIconDrawable(s, 0)?.let { renderPlain(it, 72).asImageBitmap() } }.getOrNull()
                    AppShortcut((s.shortLabel ?: s.longLabel ?: s.id).toString(), icon, s)
                }
        }.getOrDefault(emptyList())
    }

    fun open(shortcut: AppShortcut) {
        shortcut.info?.let { runCatching { launcherApps.startShortcut(it, null, null) } }
    }

    fun openAppInfo(app: AppInfo) {
        launcherApps.startAppDetailsActivity(app.component, app.user, null, null)
    }

    fun uninstall(app: AppInfo) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
            .putExtra(Intent.EXTRA_USER, app.user)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Phone, messages, camera, browser and store: whichever of those exist on this device. */
    fun defaultFavoriteKeys(apps: List<AppInfo>): List<String> {
        val pm = context.packageManager
        val me = Process.myUserHandle()
        val packages = listOfNotNull(
            resolvePackage(pm, Intent(Intent.ACTION_DIAL)),
            Telephony.Sms.getDefaultSmsPackage(context),
            resolvePackage(pm, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            resolvePackage(pm, Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))),
            "com.android.vending",
            resolvePackage(pm, Intent(AlarmClock.ACTION_SHOW_ALARMS)),
        ).distinct()
        return packages.mapNotNull { pkg ->
            apps.firstOrNull { it.packageName == pkg && it.user == me }?.key
        }.take(5)
    }

    private fun resolvePackage(pm: PackageManager, intent: Intent): String? {
        val resolved = pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        if (resolved != null && resolved != "android" && !resolved.contains("resolver")) return resolved
        return pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull()?.activityInfo?.packageName
    }

    private fun keyOf(component: ComponentName, user: UserHandle): String =
        "${component.packageName}/${component.className}#${userManager.getSerialNumberForUser(user)}"

    private fun toAppInfo(info: LauncherActivityInfo, key: String): AppInfo {
        val drawable = info.getIcon(0)
        val adaptive = drawable as? AdaptiveIconDrawable
        val native = renderPlain(drawable).asImageBitmap()
        // The app's own themed glyph if it has one, else one cut from its artwork. The full-size
        // artwork is only needed for that, so it isn't kept.
        val glyph = adaptive?.monochrome?.let { renderLayer(it, Glyphs.SIZE).asImageBitmap() }
            ?: Glyphs.extract(if (adaptive != null) renderAdaptive(adaptive).asImageBitmap() else native, fullBleed = adaptive != null)
        val label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName }
        return AppInfo(
            key = key,
            label = label,
            component = info.componentName,
            user = info.user,
            native = native,
            glyph = glyph,
            autoGroup = AppGroups.classify(info.componentName.packageName, label, info.applicationInfo.category),
        )
    }

    /** Adaptive layers are 108dp with a 72dp visible area: draw so the visible area fills the bitmap. */
    private fun renderAdaptive(d: AdaptiveIconDrawable): Bitmap {
        val bmp = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        listOfNotNull(d.background, d.foreground).forEach { layer -> drawBleed(layer, canvas, ICON_PX) }
        return bmp
    }

    private fun renderLayer(layer: Drawable, px: Int): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        drawBleed(layer, Canvas(bmp), px)
        return bmp
    }

    private fun drawBleed(layer: Drawable, canvas: Canvas, px: Int) {
        val inset = px / 4
        val l = layer.mutate()
        l.setBounds(-inset, -inset, px + inset, px + inset)
        l.draw(canvas)
    }

    private fun renderPlain(d: Drawable, px: Int = ICON_PX): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val l = d.mutate()
        l.setBounds(0, 0, px, px)
        l.draw(Canvas(bmp))
        return bmp
    }

    companion object {
        private const val ICON_PX = 168
    }
}
