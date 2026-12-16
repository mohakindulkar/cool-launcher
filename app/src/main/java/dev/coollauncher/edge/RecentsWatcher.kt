package dev.coollauncher.edge

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Learns what's really in Android's Recents list by reading the Recents screen itself.
 *
 * Without Shizuku, Android gives other apps no way to see the Recents list, and usage data
 * can't tell a closed app from one that's still open. But the Recents screen shows a card per
 * open app, labelled with the app's name, and an accessibility service can read those labels.
 * So each time you open Recents, this notes which apps have cards; swiping a card away or
 * tapping Clear all updates it. Apps you open afterwards are added on top by the service.
 *
 * Until you've opened Recents once after the service starts, [known] is null and the caller
 * falls back to usage data.
 */
class RecentsWatcher(
    private val pm: PackageManager,
    private val ownPackage: String,
    private val main: Handler,
    private val prefs: android.content.SharedPreferences,
) {
    /** Packages with a card in Recents the last time it was on screen, in card order. Kept across restarts. */
    var known: List<String>? = prefs.getString(KEY, null)?.split(',')?.filter { it.isNotBlank() }
        private set
    /** When [known] was last confirmed, in wall-clock millis. */
    var knownAt = prefs.getLong(KEY_AT, 0L)
        private set

    private var inRecents = false
    private var recentsPkg: String? = null
    private var session: MutableList<String>? = null
    private var lastScan: List<String> = emptyList()
    private var lastScanEmpty = false
    private var labels: Map<String, String> = emptyMap()
    private var labelsAt = 0L
    private var homes: Set<String> = emptySet()

    private val scan = Runnable { scanNow() }
    var root: () -> AccessibilityNodeInfo? = { null }

    fun onEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val cls = event.className?.toString().orEmpty()
                // With this launcher as home, the phone's own launcher only ever shows Recents.
                val isRecents = pkg in otherHomes() ||
                    (pkg == "com.android.systemui" && cls.contains("Recents"))
                if (isRecents) {
                    if (!inRecents) {
                        inRecents = true
                        session = mutableListOf()
                        lastScan = emptyList()
                        lastScanEmpty = false
                    }
                    recentsPkg = pkg
                    schedule(120)
                } else if (inRecents && pkg != "com.android.systemui") {
                    leave(destination = pkg)
                }
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> if (inRecents && pkg == recentsPkg) schedule(150)
        }
    }

    private fun schedule(delay: Long) {
        main.removeCallbacks(scan)
        main.postDelayed(scan, delay)
    }

    private fun leave(destination: String) {
        main.removeCallbacks(scan)
        inRecents = false
        val seen = session ?: return
        session = null
        when {
            // Clear all, then straight home: nothing is left.
            lastScanEmpty && destination == ownPackage -> commit(emptyList())
            // The screen was torn down mid-animation: keep what we last saw.
            seen.isEmpty() -> Unit
            else -> commit(seen)
        }
    }

    private fun commit(list: List<String>) {
        known = list.toList()
        knownAt = System.currentTimeMillis()
        prefs.edit().putString(KEY, list.joinToString(",")).putLong(KEY_AT, knownAt).apply()
    }

    private companion object {
        const val KEY = "recents_known"
        const val KEY_AT = "recents_known_at"
    }

    private fun scanNow() {
        if (!inRecents) return
        val node = runCatching { root() }.getOrNull() ?: return
        if (node.packageName?.toString() != recentsPkg) return
        val found = LinkedHashSet<String>()
        var clearedText = false
        walk(node, 0) { text ->
            if (text.contains("no recent", ignoreCase = true)) clearedText = true
            match(text)?.let { found += it }
        }
        val now = found.toList()
        val sessionList = session ?: return
        when {
            now.isEmpty() -> {
                lastScanEmpty = true
                if (clearedText) { sessionList.clear(); commit(emptyList()) }
            }
            // Only removals since the last look: cards were swiped away.
            lastScan.isNotEmpty() && lastScan.containsAll(now) && now.size < lastScan.size -> {
                lastScanEmpty = false
                sessionList.removeAll((lastScan - now.toSet()).toSet())
                commit(sessionList)
            }
            else -> {
                lastScanEmpty = false
                now.forEach { if (it !in sessionList) sessionList += it }
                commit(sessionList)
            }
        }
        lastScan = now
    }

    private fun walk(node: AccessibilityNodeInfo, depth: Int, visit: (String) -> Unit) {
        if (depth > 30) return
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let(visit)
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let(visit)
        for (i in 0 until node.childCount) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            walk(child, depth + 1, visit)
        }
    }

    /** The app whose name this card text starts with; the longest name wins ("Phone Manager" over "Phone"). */
    private fun match(text: String): String? {
        val t = text.trim()
        if (t.length < 2) return null
        var best: String? = null
        var bestLen = 0
        for ((label, pkg) in labelMap()) {
            if (label.length <= bestLen) continue
            if (t.equals(label, true) || (t.startsWith(label, true) && !t[label.length].isLetterOrDigit())) {
                best = pkg; bestLen = label.length
            }
        }
        return best?.takeIf { it != ownPackage }
    }

    private fun labelMap(): Map<String, String> {
        val now = SystemClock.elapsedRealtime()
        if (labels.isEmpty() || now - labelsAt > 10 * 60_000) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            labels = runCatching {
                pm.queryIntentActivities(intent, 0).associate { it.loadLabel(pm).toString().trim() to it.activityInfo.packageName }
                    .filterKeys { it.length >= 2 }
            }.getOrDefault(emptyMap())
            labelsAt = now
        }
        return labels
    }

    private fun otherHomes(): Set<String> {
        if (homes.isEmpty()) {
            homes = runCatching {
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                    .mapTo(HashSet()) { it.activityInfo.packageName } - ownPackage - "com.android.settings"
            }.getOrDefault(emptySet())
        }
        return homes
    }
}
