package dev.coollauncher.data

import org.json.JSONArray
import org.json.JSONObject

/** A backup that has been read and checked, ready to put in place. A null setting goes back to its default. */
class Backup(val settings: Map<String, Any?>, val savedAt: Long, val version: String, val forFriend: Boolean) {
    /** Changes what's in the Vault or whether it locks, so whoever restores it has to unlock it first. */
    val touchesVault get() = VAULT.any { it in settings }

    fun count(key: String): Int = when (val v = settings[key]) {
        is Set<*> -> v.size
        is String -> v.lines().count { it.isNotBlank() }
        else -> 0
    }

    companion object {
        private const val APP = "Cool Launcher"
        private const val FORMAT = 1
        /** Bigger than any real backup; a wrong file picked by mistake isn't read to the end. */
        const val MAX_BYTES = 1 shl 20

        private val VAULT = setOf("hidden_packages", "vault_lock")
        /** Yours alone: left out of what you give someone else. */
        private val PRIVATE = VAULT + "weather_place"

        /**
         * Every saved setting as text. [forFriend] leaves out your weather district and every trace of
         * your hidden apps, wherever they turn up.
         */
        fun write(prefs: Prefs, version: String, forFriend: Boolean, now: Long = System.currentTimeMillis()): String {
            val hidden = if (forFriend) prefs.hiddenPackages.value else emptySet()
            fun shown(entry: String) = entry.split('=', '/', '#', ':', '|').none { it in hidden }
            val out = JSONObject()
            for ((key, value) in prefs.saved()) {
                if (forFriend && key in PRIVATE) continue
                out.put(key, when (value) {
                    null -> JSONObject.NULL
                    is Set<*> -> JSONArray(value.map { it.toString() }.filter(::shown).sorted())
                    is String -> value.lines().filter(::shown).joinToString("\n")
                    else -> value
                })
            }
            return JSONObject().put("app", APP).put("format", FORMAT).put("version", version).put("saved", now).put("forFriend", forFriend).put("settings", out).toString(2)
        }

        /** Null if [text] isn't one of ours. A setting this version doesn't know, or can't be right, is skipped. */
        fun read(prefs: Prefs, text: String): Backup? = runCatching {
            val o = JSONObject(text)
            if (o.getString("app") != APP || o.getInt("format") != FORMAT) return null
            val given = o.getJSONObject("settings")
            val forFriend = o.optBoolean("forFriend")
            val settings = HashMap<String, Any?>()
            for (key in given.keys()) {
                val value = when (val v = given.get(key)) {
                    JSONObject.NULL -> null
                    is JSONArray -> (0 until v.length()).mapTo(LinkedHashSet()) { v.get(it) }
                    else -> v
                }
                if (prefs.accepts(key, value) && !(forFriend && key in PRIVATE)) settings[key] = value
            }
            Backup(settings, o.optLong("saved"), o.optString("version"), forFriend).takeIf { settings.isNotEmpty() }
        }.getOrNull()
    }
}
