package com.gildroid.home.data

import com.gildroid.home.R

/** A flat icon for an app on the shortcut bar. [name] is what gets saved. */
data class BarGlyph(val name: String, val drawable: Int, val label: String)

/** The flat icons an app on the shortcut bar can have, and a guess at the one that fits an app. */
object BarGlyphs {
    val all = listOf(
        BarGlyph("gemini", R.drawable.glyph_bar_gemini, "Sparkle"),
        BarGlyph("sparkles", R.drawable.glyph_bar_sparkles, "Sparkles"),
        BarGlyph("chat", R.drawable.glyph_bar_chat, "Chat"),
        BarGlyph("mail", R.drawable.glyph_bar_mail, "Mail"),
        BarGlyph("people", R.drawable.glyph_bar_people, "People"),
        BarGlyph("camera", R.drawable.glyph_bar_camera, "Camera"),
        BarGlyph("photos", R.drawable.glyph_bar_photos, "Photos"),
        BarGlyph("play", R.drawable.glyph_bar_play, "Video"),
        BarGlyph("tv", R.drawable.glyph_bar_tv, "TV"),
        BarGlyph("mic", R.drawable.glyph_bar_mic, "Microphone"),
        BarGlyph("music", R.drawable.glyph_music, "Music"),
        BarGlyph("pin", R.drawable.glyph_bar_pin, "Map"),
        BarGlyph("car", R.drawable.glyph_bar_car, "Car"),
        BarGlyph("send", R.drawable.glyph_bar_send, "Paper plane"),
        BarGlyph("calendar", R.drawable.glyph_bar_calendar, "Calendar"),
        BarGlyph("clock", R.drawable.glyph_bar_clock, "Clock"),
        BarGlyph("bell", R.drawable.glyph_bar_bell, "Bell"),
        BarGlyph("notes", R.drawable.glyph_bar_notes, "Notes"),
        BarGlyph("book", R.drawable.glyph_bar_book, "Book"),
        BarGlyph("news", R.drawable.glyph_bar_news, "News"),
        BarGlyph("translate", R.drawable.glyph_bar_translate, "Languages"),
        BarGlyph("calculator", R.drawable.glyph_bar_calculator, "Calculator"),
        BarGlyph("wallet", R.drawable.glyph_bar_wallet, "Wallet"),
        BarGlyph("cart", R.drawable.glyph_bar_cart, "Shopping"),
        BarGlyph("coffee", R.drawable.glyph_bar_coffee, "Coffee"),
        BarGlyph("heart", R.drawable.glyph_bar_heart, "Heart"),
        BarGlyph("dumbbell", R.drawable.glyph_bar_dumbbell, "Fitness"),
        BarGlyph("controller", R.drawable.glyph_bar_controller, "Games"),
        BarGlyph("cloud", R.drawable.glyph_bar_cloud, "Cloud"),
        BarGlyph("folder", R.drawable.glyph_bar_folder, "Files"),
        BarGlyph("lock", R.drawable.glyph_bar_lock, "Lock"),
        BarGlyph("code", R.drawable.glyph_bar_code, "Code"),
        BarGlyph("settings", R.drawable.glyph_bar_settings, "Settings"),
        BarGlyph("home", R.drawable.glyph_bar_home, "Home"),
        BarGlyph("phone", R.drawable.glyph_phone, "Phone"),
        BarGlyph("globe", R.drawable.glyph_browser, "Globe"),
        BarGlyph("star", R.drawable.glyph_bar_star, "Star"),
    )
    private val byName = all.associateBy { it.name }

    /** The icon called [name], or the star when there's no such icon (any more). */
    fun named(name: String?): BarGlyph = byName[name] ?: byName.getValue("star")

    /** Words in an app's name or package, and the icon they suggest; the first match wins. */
    private val hints = listOf(
        "gemini" to listOf("gemini", "bard", "googleassistant", "assistant"),
        "sparkles" to listOf("chatgpt", "openai", "claude", "anthropic", "copilot", "perplexity", "grok", "deepseek", "mistral", "llama", " ai", ".ai"),
        "lock" to listOf("authenticator", "bitwarden", "password", "1password", "keepass", "vpn", "aegis", "2fa", "proton pass"),
        "mail" to listOf("mail", "outlook", "proton", "inbox", "fastmail", "email"),
        "chat" to listOf("messag", "whatsapp", "signal", "telegram", "discord", "slack", "chat", "sms", "beeper", "matrix", "element"),
        "people" to listOf("contacts", "facebook", "instagram", "bluesky", "mastodon", "threads", "twitter", "linkedin", "social", "snapchat"),
        "camera" to listOf("camera"),
        "photos" to listOf("photo", "gallery", "immich"),
        "music" to listOf("music", "spotify", "symfonium", "poweramp", "deezer", "tidal", "soundcloud", "bandcamp", "radio"),
        "play" to listOf("youtube", "video", "netflix", "twitch", "vlc", "mpv", "newpipe", "tubular", "jellyfin", "plex", "hulu", "disney", "prime video", "tiktok"),
        "tv" to listOf("tv", "chromecast", "roku"),
        "mic" to listOf("podcast", "recorder", "voice", "antennapod", "pocket casts", "audible"),
        "pin" to listOf("maps", "map", "waze", "organic", "osmand", "transit", "citymapper"),
        "car" to listOf("uber", "lyft", "android auto", "car", "tesla", "parking"),
        "send" to listOf("flight", "airline", "airbnb", "booking", "travel", "trip", "expedia", "hopper"),
        "calendar" to listOf("calendar", "agenda", "etar"),
        "clock" to listOf("clock", "alarm", "timer"),
        "bell" to listOf("notif", "reminder"),
        "notes" to listOf("keep", "notes", "notion", "obsidian", "joplin", "docs", "word", "markor", "journal", "scribidib"),
        "book" to listOf("book", "kindle", "libby", "reader", "koreader", "moon+", "buchmory", "bible", "dictionary", "word nerd"),
        "news" to listOf("news", "reddit", "feed", "rss", "medium", "substack"),
        "translate" to listOf("translat", "duolingo", "lingwah", "language"),
        "calculator" to listOf("calc"),
        "wallet" to listOf("bank", "wallet", "pay", "venmo", "cash", "money", "finance", "credit", "chase", "revolut", "monzo", "coinbase"),
        "cart" to listOf("amazon", "shop", "store", "ebay", "etsy", "temu", "walmart", "target", "aliexpress", "market"),
        "coffee" to listOf("coffee", "starbucks", "food", "doordash", "eats", "grubhub", "recipe", "ordelees", "restaurant"),
        "heart" to listOf("health", "fitbit", "samsung health", "period", "medical", "mychart"),
        "dumbbell" to listOf("fit", "strava", "gym", "workout", "run", "hevy", "strong"),
        "controller" to listOf("game", "steam", "xbox", "playstation", "nintendo", "chess", "minecraft", "roblox"),
        "cloud" to listOf("weather", "cloud", "drive", "dropbox", "onedrive", "nextcloud"),
        "folder" to listOf("files", "file manager", "documents"),
        "code" to listOf("github", "gitlab", "termux", "code", "terminal", "ssh"),
        "settings" to listOf("settings", "tasker", "shizuku"),
        "home" to listOf("home", "nest", "smartthings", "hue", "alexa"),
        "phone" to listOf("phone", "dialer", "call"),
        "globe" to listOf("browser", "chrome", "firefox", "kiwi", "brave", "vivaldi", "opera", "edge", "duckduckgo", "web"),
        "star" to listOf("favourite", "favorite"),
    )

    /** The icon that probably fits an app, from its name and package name. */
    fun suggest(label: String, packageName: String): String {
        val text = " " + label.lowercase() + " " + packageName.lowercase().replace('_', ' ')
        return hints.firstOrNull { (_, words) -> words.any { it in text } }?.first ?: "star"
    }
}
