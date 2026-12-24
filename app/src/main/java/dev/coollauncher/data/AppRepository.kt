package dev.coollauncher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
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
import dev.coollauncher.ui.neon.Glyphs
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

data class AppInfo(
    val key: String,
    val label: String,
    val component: ComponentName,
    val user: UserHandle,
    /** The icon as the app ships it, in the system's icon shape. Only made while icons are shown that way. */
    val native: ImageBitmap?,
    /** The icon as a one-colour sign. Only made while hex signs are on. */
    val glyph: ImageBitmap?,
    /** Group picked automatically; the user can override it. */
    val autoGroup: String = AppGroups.OTHER,
) {
    val packageName: String get() = component.packageName
}

/** One of an app's own shortcuts, like "New chat". */
class AppShortcut(val label: String, val icon: ImageBitmap?, internal val info: ShortcutInfo? = null)

class AppRepository(private val context: Context) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val cache = ConcurrentHashMap<String, AppInfo>()

    /**
     * Every app, with its icon drawn one way: as hex [signs], or as the app ships it. They're drawn
     * here so scrolling never waits for one, and only one way, because 120 apps in both take 18 MB.
     */
    suspend fun loadAll(signs: Boolean): List<AppInfo> = withContext(Dispatchers.Default) {
        val found = launcherApps.profiles.flatMap { user ->
            launcherApps.getActivityList(null, user).filter { it.componentName.packageName != context.packageName }.map { keyOf(it.componentName, user) to it }
        }
        // Drawing icons is most of the work; three at a time leaves cores for the UI.
        val result = found.chunked((found.size / 3 + 1)).map { part ->
            async { part.map { (key, info) -> cache[key]?.takeIf { (it.glyph != null) == signs } ?: toAppInfo(info, key, signs).also { cache[key] = it } } }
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

    fun launch(app: AppInfo, bounds: Rect?, options: Bundle?) {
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

    /** One app's own icon, for the few places that show it even while hex signs are on. */
    suspend fun ownIcon(app: AppInfo): ImageBitmap? = app.native ?: withContext(Dispatchers.Default) {
        runCatching { launcherApps.resolveActivity(Intent().setComponent(app.component), app.user)?.getIcon(0)?.let { renderPlain(it).asImageBitmap() } }.getOrNull()
    }

    private fun toAppInfo(info: LauncherActivityInfo, key: String, signs: Boolean): AppInfo {
        val drawable = info.getIcon(0)
        val label = info.label?.toString()?.trim().orEmpty().ifEmpty { info.componentName.packageName }
        return AppInfo(
            key = key,
            label = label,
            component = info.componentName,
            user = info.user,
            native = if (signs) null else renderPlain(drawable).asImageBitmap(),
            glyph = if (signs) glyph(drawable) else null,
            autoGroup = AppGroups.classify(info.componentName.packageName, label, info.applicationInfo.category),
        )
    }

    companion object {
        private const val ICON_PX = 168

        /** The app's own themed glyph if it has one, else one cut from its artwork. Alpha only: a quarter of the memory. */
        fun glyph(icon: Drawable): ImageBitmap {
            val adaptive = icon as? AdaptiveIconDrawable ?: return Glyphs.extract(renderPlain(icon), fullBleed = false)
            val own = adaptive.monochrome
            if (own != null) return render(Glyphs.SIZE, Bitmap.Config.ALPHA_8) { bleed(own, it, Glyphs.SIZE) }.asImageBitmap()
            val art = render(ICON_PX) { g -> listOfNotNull(adaptive.background, adaptive.foreground).forEach { bleed(it, g, ICON_PX) } }
            return Glyphs.extract(art, fullBleed = true)
        }

        private fun render(px: Int, config: Bitmap.Config = Bitmap.Config.ARGB_8888, draw: (Canvas) -> Unit): Bitmap =
            Bitmap.createBitmap(px, px, config).also { draw(Canvas(it)) }

        private fun renderPlain(icon: Drawable, px: Int = ICON_PX): Bitmap = render(px) { icon.mutate().apply { setBounds(0, 0, px, px) }.draw(it) }

        /** Adaptive layers are 108dp with a 72dp visible area: draw so the visible area fills the bitmap. */
        private fun bleed(layer: Drawable, canvas: Canvas, px: Int) =
            layer.mutate().apply { setBounds(-px / 4, -px / 4, px + px / 4, px + px / 4) }.draw(canvas)
    }
}
