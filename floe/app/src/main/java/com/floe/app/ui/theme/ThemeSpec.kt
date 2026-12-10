package com.floe.app.ui.theme

import org.json.JSONException
import org.json.JSONObject

/**
 * A Floe theme, as read from a theme file: colours for dark and/or light, fonts, corner
 * sizes and how a few parts of the app are laid out. The built-in themes are theme files
 * too (in the app's assets), so anything they do, an imported theme can do. See THEMES.md.
 */
data class ThemeSpec(
    val id: String,
    val name: String,
    val author: String = "",
    val description: String = "",
    /** Colour roles (Material 3 names) for dark; null if the theme has no dark look. */
    val dark: Map<String, Long>? = null,
    /** Colour roles for light; null if the theme has no light look. */
    val light: Map<String, Long>? = null,
    /** Whether "Colours from your wallpaper" may replace the theme's colours (Android 12+). */
    val dynamicColor: Boolean = false,
    val titleFont: Font = Font.SERIF,
    /** 100 to 900. */
    val titleWeight: Int = 700,
    val bodyFont: Font = Font.DEFAULT,
    val corners: Corners = Corners(),
    val layout: Layout = Layout(),
    /** Two to four colours for play buttons, icon tiles, the greeting and progress; empty for the plain accent. */
    val gradient: List<Long> = emptyList(),
) {
    enum class Font { DEFAULT, SANS, SERIF, MONO, FIGTREE }

    /** Corner radii in dp, for Material's shape sizes and for setting groups. */
    data class Corners(
        val extraSmall: Int = 4,
        val small: Int = 8,
        val medium: Int = 12,
        val large: Int = 16,
        val extraLarge: Int = 28,
        val group: Int = 24,
    )

    data class Layout(
        /** Where a screen's title sits in its bar: "start" or "center". */
        val headerAlign: String = "start",
        /** Bar buttons as plain icons or in filled circles: "plain" or "circle". */
        val headerButtons: String = "plain",
        /** Settings as flat lists or in rounded groups: "flat" or "groups". */
        val settings: String = "flat",
        /** Behind the screens: "none", a soft glow from the bottom ("cover" in the song's colours, or "accent"), or "wave" (ribbons of light on a gradient). */
        val glow: String = "none",
        /** The mini player tinted by the cover ("cover"), in the theme's colours ("plain"), or a deep shade of the cover with light text ("deep"). */
        val miniPlayer: String = "cover",
        /** The tab bar on a raised surface ("container") or on the background ("background"). */
        val navBar: String = "container",
        /** Album, playlist and artist cards: just the cover and names ("plain") or on a card ("filled"). */
        val cards: String = "plain",
        /** Rows in Your Library and search: a plain list ("plain") or each on a card ("cards"). */
        val rows: String = "plain",
        /** How bright the glow is, 0 to 100. */
        val glowStrength: Int = 55,
        /** The glow stays put ("still") or slowly drifts and breathes ("drift"). */
        val glowMotion: String = "still",
        /** The player's buttons in the theme's accent ("theme") or in the playing song's cover colour ("cover"). */
        val accent: String = "theme",
        /** Cards and panels with flat edges ("flat"), raised, bevelled ones ("bevel") or glossy ones ("gloss"). */
        val edges: String = "flat",
        /** Home's header: a greeting ("greeting") or the avatar and filter chips ("chips"). */
        val homeHeader: String = "greeting",
        /** Tab headers with a settings button ("settings") or the account's initial on the left that opens settings ("initial"). */
        val avatar: String = "settings",
        /** Search's field in the theme's colours ("filled") or light, dark text on white ("light"). */
        val searchField: String = "filled",
        /** The player's play button in the theme's primary colour ("accent") or light, a dark icon on white ("light"). */
        val playButton: String = "accent",
        /** The player's like and more buttons in tonal circles ("tonal") or as plain icons ("plain"). */
        val playerButtons: String = "tonal",
        /** Liked songs' top: a big cover ("cover"), or a wash of colour with find and sort ("find"). */
        val listHeader: String = "cover",
        /** The player: everything on one screen ("standard"), or one that scrolls on to lyrics and the artist, with the queue in a sheet ("scroll"). */
        val player: String = "standard",
        /** Liked songs' cover: the theme's accent ("accent"), or a wash from tertiaryContainer to tertiary with a white heart ("wash"). */
        val likedCover: String = "accent",
        /** Text spacing: Material's ("standard"), or letters set closer, as on a dense music app ("tight"). */
        val text: String = "standard",
    ) {
        val centered get() = headerAlign == "center"
        val circleButtons get() = headerButtons == "circle"
        val groupedSettings get() = settings == "groups"
        val filledCards get() = cards == "filled"
        val cardRows get() = rows == "cards"
        val coverAccent get() = accent == "cover"
        val bevelled get() = edges == "bevel"
        val chipsHeader get() = homeHeader == "chips"
        val initialAvatar get() = avatar == "initial"
        val tightText get() = text == "tight"
    }

    /** The colours for dark or light; a theme with one look uses it whatever the system says. */
    fun look(dark: Boolean): Map<String, Long> = when {
        dark && this.dark != null -> this.dark
        !dark && light != null -> light
        else -> this.dark ?: light ?: emptyMap()
    }

    fun isDark(wantDark: Boolean): Boolean = when {
        dark != null && light != null -> wantDark
        else -> dark != null
    }

    val hasBothLooks: Boolean get() = dark != null && light != null

    companion object {
        const val FORMAT = "floe-theme"
        const val VERSION = 1

        /** The colour roles a theme can set (Material 3's colour scheme). */
        val ROLES = listOf(
            "primary", "onPrimary", "primaryContainer", "onPrimaryContainer", "inversePrimary",
            "secondary", "onSecondary", "secondaryContainer", "onSecondaryContainer",
            "tertiary", "onTertiary", "tertiaryContainer", "onTertiaryContainer",
            "background", "onBackground", "surface", "onSurface", "surfaceVariant", "onSurfaceVariant",
            "surfaceTint", "inverseSurface", "inverseOnSurface",
            "error", "onError", "errorContainer", "onErrorContainer",
            "outline", "outlineVariant", "scrim",
            "surfaceBright", "surfaceDim", "surfaceContainerLowest", "surfaceContainerLow",
            "surfaceContainer", "surfaceContainerHigh", "surfaceContainerHighest",
        )

        private val LAYOUT_VALUES = mapOf(
            "headerAlign" to setOf("start", "center"),
            "headerButtons" to setOf("plain", "circle"),
            "settings" to setOf("flat", "groups"),
            "glow" to setOf("none", "cover", "accent", "wave"),
            "miniPlayer" to setOf("cover", "plain", "deep"),
            "navBar" to setOf("container", "background", "fade"),
            "cards" to setOf("plain", "filled"),
            "rows" to setOf("plain", "cards"),
            "glowMotion" to setOf("still", "drift"),
            "accent" to setOf("theme", "cover"),
            "edges" to setOf("flat", "bevel", "gloss"),
            "homeHeader" to setOf("greeting", "chips"),
            "avatar" to setOf("settings", "initial"),
            "searchField" to setOf("filled", "light"),
            "playButton" to setOf("accent", "light"),
            "playerButtons" to setOf("tonal", "plain"),
            "listHeader" to setOf("cover", "find"),
            "player" to setOf("standard", "scroll"),
            "likedCover" to setOf("accent", "wash"),
            "text" to setOf("standard", "tight"),
        )

        /** "#RRGGBB" or "#AARRGGBB" as ARGB. */
        fun colour(text: String): Long? {
            val hex = text.trim().removePrefix("#")
            if (hex.length != 6 && hex.length != 8) return null
            val v = hex.toLongOrNull(16) ?: return null
            return if (hex.length == 6) 0xFF000000L or v else v
        }

        fun hex(argb: Long): String =
            if ((argb ushr 24) == 0xFFL) "#%06X".format(argb and 0xFFFFFF) else "#%08X".format(argb and 0xFFFFFFFFL)

        private fun slug(s: String) = s.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "theme" }

        /** Reads a theme file; throws [IllegalArgumentException] saying what's wrong. */
        fun parse(text: String): ThemeSpec {
            val o = try {
                JSONObject(text)
            } catch (e: JSONException) {
                throw IllegalArgumentException("That file isn't a Floe theme.")
            }
            if (o.optString("format") != FORMAT) throw IllegalArgumentException("That file isn't a Floe theme.")
            if (o.optInt("version", 1) > VERSION) throw IllegalArgumentException("That theme is for a newer Floe. Update Floe to use it.")
            val name = o.optString("name").trim().ifEmpty { throw IllegalArgumentException("The theme has no name.") }
            val colours = o.optJSONObject("colors")
            fun palette(key: String): Map<String, Long>? {
                val p = colours?.optJSONObject(key) ?: return null
                val out = LinkedHashMap<String, Long>()
                for (role in p.keys()) {
                    if (role !in ROLES) throw IllegalArgumentException("\"$role\" isn't a colour Floe knows.")
                    out[role] = colour(p.optString(role)) ?: throw IllegalArgumentException("\"${p.optString(role)}\" for $role isn't a colour like #1A2B3C.")
                }
                return out
            }
            val dark = palette("dark")
            val light = palette("light")
            if (dark == null && light == null) throw IllegalArgumentException("The theme has no colours (colors.dark or colors.light).")
            val fonts = o.optJSONObject("fonts") ?: JSONObject()
            fun font(key: String, default: Font): Font {
                val v = fonts.optString(key).ifEmpty { return default }
                return Font.entries.firstOrNull { it.name.equals(v, ignoreCase = true) }
                    ?: throw IllegalArgumentException("\"$v\" isn't a font Floe has (default, sans, serif, mono or figtree).")
            }
            val g = o.optJSONArray("gradient")
            val gradient = if (g == null) emptyList() else (0 until g.length()).map { i ->
                colour(g.optString(i)) ?: throw IllegalArgumentException("\"${g.optString(i)}\" in gradient isn't a colour like #1A2B3C.")
            }
            if (gradient.size == 1 || gradient.size > 4) throw IllegalArgumentException("A gradient needs two to four colours.")
            val c = o.optJSONObject("corners") ?: JSONObject()
            val d = Corners()
            fun corner(key: String, default: Int) = c.optInt(key, default).coerceIn(0, 64)
            val l = o.optJSONObject("layout") ?: JSONObject()
            val dl = Layout()
            fun choice(key: String, default: String): String {
                val v = l.optString(key).ifEmpty { return default }
                if (v !in LAYOUT_VALUES.getValue(key)) throw IllegalArgumentException("layout.$key can be ${LAYOUT_VALUES.getValue(key).joinToString(" or ")}, not \"$v\".")
                return v
            }
            return ThemeSpec(
                id = slug(o.optString("id").ifEmpty { name }),
                name = name.take(60),
                author = o.optString("author").trim().take(60),
                description = o.optString("description").trim().take(200),
                dark = dark,
                light = light,
                dynamicColor = o.optBoolean("dynamicColor", false),
                titleFont = font("title", Font.SERIF),
                titleWeight = fonts.optInt("titleWeight", 700).coerceIn(100, 900) / 100 * 100,
                bodyFont = font("body", Font.DEFAULT),
                corners = Corners(
                    corner("extraSmall", d.extraSmall), corner("small", d.small), corner("medium", d.medium),
                    corner("large", d.large), corner("extraLarge", d.extraLarge), corner("group", d.group),
                ),
                layout = Layout(
                    choice("headerAlign", dl.headerAlign), choice("headerButtons", dl.headerButtons), choice("settings", dl.settings),
                    choice("glow", dl.glow), choice("miniPlayer", dl.miniPlayer), choice("navBar", dl.navBar),
                    choice("cards", dl.cards), choice("rows", dl.rows),
                    l.optInt("glowStrength", dl.glowStrength).coerceIn(0, 100), choice("glowMotion", dl.glowMotion),
                    choice("accent", dl.accent), choice("edges", dl.edges),
                    choice("homeHeader", dl.homeHeader), choice("avatar", dl.avatar), choice("searchField", dl.searchField),
                    choice("playButton", dl.playButton), choice("playerButtons", dl.playerButtons),
                    choice("listHeader", dl.listHeader), choice("player", dl.player), choice("likedCover", dl.likedCover), choice("text", dl.text),
                ),
                gradient = gradient,
            )
        }

        /** The theme as a file, to share or to start a new one from. */
        fun write(t: ThemeSpec): String {
            fun palette(p: Map<String, Long>) = JSONObject().apply { p.forEach { (k, v) -> put(k, hex(v)) } }
            val colours = JSONObject()
            t.dark?.let { colours.put("dark", palette(it)) }
            t.light?.let { colours.put("light", palette(it)) }
            return JSONObject()
                .put("format", FORMAT).put("version", VERSION)
                .put("id", t.id).put("name", t.name).put("author", t.author).put("description", t.description)
                .put("dynamicColor", t.dynamicColor)
                .put("fonts", JSONObject().put("title", t.titleFont.name.lowercase()).put("titleWeight", t.titleWeight).put("body", t.bodyFont.name.lowercase()))
                .put(
                    "corners",
                    JSONObject().put("extraSmall", t.corners.extraSmall).put("small", t.corners.small).put("medium", t.corners.medium)
                        .put("large", t.corners.large).put("extraLarge", t.corners.extraLarge).put("group", t.corners.group),
                )
                .put(
                    "layout",
                    JSONObject().put("headerAlign", t.layout.headerAlign).put("headerButtons", t.layout.headerButtons).put("settings", t.layout.settings)
                        .put("glow", t.layout.glow).put("miniPlayer", t.layout.miniPlayer).put("navBar", t.layout.navBar)
                        .put("cards", t.layout.cards).put("rows", t.layout.rows)
                        .put("glowStrength", t.layout.glowStrength).put("glowMotion", t.layout.glowMotion)
                        .put("accent", t.layout.accent).put("edges", t.layout.edges)
                        .put("homeHeader", t.layout.homeHeader).put("avatar", t.layout.avatar).put("searchField", t.layout.searchField)
                        .put("playButton", t.layout.playButton).put("playerButtons", t.layout.playerButtons)
                        .put("listHeader", t.layout.listHeader).put("player", t.layout.player).put("likedCover", t.layout.likedCover).put("text", t.layout.text),
                )
                .put("gradient", org.json.JSONArray().apply { t.gradient.forEach { put(hex(it)) } })
                .put("colors", colours)
                .toString(2)
        }
    }
}
