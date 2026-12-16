package dev.coollauncher.data

import android.content.pm.ApplicationInfo

/**
 * Sorts apps into groups on the device, with no network and no account.
 * Uses the category the app declares to Android, then its package name and label.
 */
object AppGroups {
    const val CHAT = "Chat"
    const val SOCIAL = "Social"
    const val MUSIC = "Music & audio"
    const val VIDEO = "Watch"
    const val PHOTOS = "Camera & photos"
    const val GAMES = "Games"
    const val WORK = "Work"
    const val MONEY = "Money"
    const val SHOPPING = "Shopping & food"
    const val TRAVEL = "Maps & travel"
    const val READING = "News & reading"
    const val HEALTH = "Health"
    const val GOOGLE = "Google"
    const val SYSTEM = "System"
    const val OTHER = "Everything else"

    /** Display order: the groups people open most come first. */
    val order = listOf(CHAT, SOCIAL, MUSIC, VIDEO, PHOTOS, GAMES, WORK, MONEY, SHOPPING, TRAVEL, READING, HEALTH, GOOGLE, SYSTEM, OTHER)

    private val rules: List<Pair<String, List<String>>> = listOf(
        CHAT to listOf("whatsapp", "telegram", "messenger", "signal", "messaging", "sms", "mms", "discord", "wechat", "line.android", "viber", "snapchat", "beeper", "kakao"),
        SOCIAL to listOf("instagram", "facebook", "twitter", "x.android", "threads", "reddit", "linkedin", "pinterest", "tumblr", "mastodon", "bluesky", "tiktok", "musically", "quora", "moj", "sharechat"),
        MUSIC to listOf("spotify", "music", "soundcloud", "podcast", "audible", "radio", "gaana", "jiosaavn", "wynk", "deezer", "tidal", "shazam", "pocketcasts", "audio", "equalizer"),
        VIDEO to listOf("youtube", "netflix", "primevideo", "amazon.avod", "hotstar", "disney", "jiocinema", "sonyliv", "zee5", "mxplayer", "vlc", "video", "twitch", "plex", "crunchyroll", "hulu", "tv"),
        PHOTOS to listOf("camera", "photo", "gallery", "snapseed", "lightroom", "picsart", "vsco", "lens", "capcut", "inshot", "canva", "scanner"),
        GAMES to listOf("game", "games", "pubg", "bgmi", "freefire", "dts.freefire", "supercell", "mihoyo", "hoyoverse", "riot", "roblox", "minecraft", "mojang", "chess", "ludo", "stage", "z-tune"),
        WORK to listOf("docs", "sheets", "slides", "drive", "notion", "office", "word", "excel", "powerpoint", "calendar", "keep", "notes", "gmail", "outlook", "mail", "slack", "teams", "zoom", "meet", "todo", "tasks", "trello", "asana", "jira", "github", "obsidian", "evernote", "dropbox", "onedrive", "authenticator", "chatgpt", "claude", "gemini", "anthropic", "openai", "perplexity", "copilot"),
        MONEY to listOf("bank", "pay", "upi", "wallet", "paytm", "phonepe", "paisa", "finance", "money", "crypto", "zerodha", "groww", "kite", "upstox", "cred", "invest", "mutual", "sbi", "hdfc", "icici", "axis", "kotak", "revolut", "paypal", "venmo"),
        SHOPPING to listOf("amazon.mShop", "shopping", "flipkart", "myntra", "meesho", "ajio", "nykaa", "shop", "store.android", "swiggy", "zomato", "blinkit", "zepto", "bigbasket", "instamart", "dunzo", "ubereats", "doordash", "ebay", "etsy", "temu", "shein"),
        TRAVEL to listOf("maps", "uber", "olacabs", "rapido", "irctc", "railyatri", "makemytrip", "goibibo", "booking", "airbnb", "cleartrip", "ixigo", "redbus", "indigo", "travel", "transit", "waze", "here.app"),
        READING to listOf("news", "inshorts", "kindle", "books", "reader", "medium", "flipboard", "dailyhunt", "pocket", "feedly", "manga", "comic", "wattpad", "dictionary", "translate", "duolingo"),
        HEALTH to listOf("fit", "health", "strava", "garmin", "samsung.health", "mi.health", "zepp", "noise", "boat", "workout", "yoga", "calm", "headspace", "sleep", "period", "flo", "healthify", "cult", "steps", "medication", "pharmeasy", "1mg"),
        GOOGLE to listOf("com.google.android.googlequicksearchbox", "com.google.android.apps.bard", "com.google.android.apps.googleassistant", "com.google.android.apps.nbu", "com.google.android.apps.subscriptions"),
        SYSTEM to listOf("settings", "clock", "deskclock", "calculator", "files", "filemanager", "documentsui", "contacts", "dialer", "phone", "vending", "vivo", "iqoo", "bbk", "compass", "weather", "recorder", "soundrecorder", "backup", "security", "imanager", "launcher", "theme", "wallpaper", "shizuku", "accessibility", "nfc", "bluetooth", "flashlight", "torch", "battery", "vpn"),
    )

    fun classify(packageName: String, label: String, category: Int): String {
        val hay = "${packageName.lowercase()} ${label.lowercase()}"
        // Exact package matches first (the GOOGLE rules are full package names).
        rules.firstOrNull { (_, keys) -> keys.any { it.contains('.') && it.count { c -> c == '.' } >= 3 && packageName == it } }
            ?.let { return it.first }
        when (category) {
            ApplicationInfo.CATEGORY_GAME -> return GAMES
            ApplicationInfo.CATEGORY_SOCIAL -> if (!matches(hay, CHAT)) return SOCIAL
            ApplicationInfo.CATEGORY_AUDIO -> return MUSIC
            ApplicationInfo.CATEGORY_VIDEO -> return VIDEO
            ApplicationInfo.CATEGORY_IMAGE -> return PHOTOS
            ApplicationInfo.CATEGORY_NEWS -> return READING
            ApplicationInfo.CATEGORY_MAPS -> return TRAVEL
        }
        rules.firstOrNull { (group, _) -> matches(hay, group) }?.let { return it.first }
        if (category == ApplicationInfo.CATEGORY_PRODUCTIVITY) return WORK
        if (packageName.startsWith("com.google.")) return GOOGLE
        if (packageName.startsWith("com.android.")) return SYSTEM
        return OTHER
    }

    private fun matches(hay: String, group: String): Boolean =
        rules.first { it.first == group }.second.any { key -> hay.contains(key.lowercase()) }
}
