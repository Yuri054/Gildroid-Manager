package com.gildroid.home.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

/** How favourites look on the home screen. */
enum class FavouriteStyle(val label: String) { ICONS("With icons"), NAMES("Names only") }

/** Where the weather is for. */
enum class WeatherSource(val label: String) { OFF("Off"), LOCATION("Where you are"), CITY("A place you choose") }

enum class TempUnit(val label: String) { AUTO("Automatic"), CELSIUS("Celsius"), FAHRENHEIT("Fahrenheit") }

/** A place chosen for the weather. */
data class Place(val name: String, val latitude: Double, val longitude: Double)

/** User preferences, kept in SharedPreferences and exposed as StateFlows. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(prefs.getString("theme_mode", null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _dynamicColor = MutableStateFlow(prefs.getBoolean("dynamic_color", true))
    val dynamicColor: StateFlow<Boolean> = _dynamicColor.asStateFlow()

    private val _showWord = MutableStateFlow(prefs.getBoolean("show_word", true))
    /** Word Nerd's word of the day on the home screen. */
    val showWord: StateFlow<Boolean> = _showWord.asStateFlow()

    private val _showFamily = MutableStateFlow(prefs.getBoolean("show_family", true))
    /** The row of Gildroid apps at the bottom of the home screen. */
    val showFamily: StateFlow<Boolean> = _showFamily.asStateFlow()

    private val _hiddenFamily = MutableStateFlow(prefs.getStringSet("hidden_family", null).orEmpty().toSet())
    /** Gildroid apps (by package name) left out of the row; the rest show. */
    val hiddenFamily: StateFlow<Set<String>> = _hiddenFamily.asStateFlow()

    fun setFamilyShown(packageName: String, shown: Boolean) {
        val now = if (shown) _hiddenFamily.value - packageName else _hiddenFamily.value + packageName
        _hiddenFamily.value = now
        prefs.edit().putStringSet("hidden_family", now).apply()
    }

    private val _hiddenProgress = MutableStateFlow(prefs.getStringSet("hidden_progress", null).orEmpty().toSet())
    /** Gildroid apps left off the progress page, by package name; separate from the row's. */
    val hiddenProgress: StateFlow<Set<String>> = _hiddenProgress.asStateFlow()

    fun setProgressShown(packageName: String, shown: Boolean) {
        val now = if (shown) _hiddenProgress.value - packageName else _hiddenProgress.value + packageName
        _hiddenProgress.value = now
        prefs.edit().putStringSet("hidden_progress", now).apply()
    }

    private val _familySpot = MutableStateFlow(prefs.getInt("family_row", -1).takeIf { it >= 0 })
    /**
     * Which row of the home screen's grid (as BarSpot's rows) the Gildroid apps sit on,
     * or null for their usual place above the bar at the bottom.
     */
    val familySpot: StateFlow<Int?> = _familySpot.asStateFlow()

    fun setFamilySpot(row: Int?) {
        _familySpot.value = row
        prefs.edit().apply { if (row == null) remove("family_row") else putInt("family_row", row) }.apply()
    }

    private val _widgetId = MutableStateFlow(prefs.getInt("widget_id", 0).takeIf { it > 0 })
    /** The widget on the home screen (the system's id for it), or null for none. */
    val widgetId: StateFlow<Int?> = _widgetId.asStateFlow()

    fun setWidgetId(id: Int?) {
        _widgetId.value = id
        prefs.edit().apply { if (id == null) remove("widget_id") else putInt("widget_id", id) }.apply()
    }

    private val _screens = MutableStateFlow(Screen.decode(prefs.getString("screens", null)))
    /** The screens you've added, in order. */
    val screens: StateFlow<List<Screen>> = _screens.asStateFlow()

    fun addScreen() {
        val now = _screens.value
        if (now.size < Screen.MAX_SCREENS) saveScreens(now + Screen((now.maxOfOrNull { it.id } ?: 0) + 1))
    }

    fun removeScreen(id: Int) = saveScreens(_screens.value.filterNot { it.id == id })

    fun updateScreen(id: Int, change: (Screen) -> Screen) = saveScreens(_screens.value.map { if (it.id == id) change(it) else it })

    private fun saveScreens(screens: List<Screen>) {
        _screens.value = screens
        prefs.edit().putString("screens", Screen.encode(screens)).apply()
    }

    /** Which added screen the pending widget is for; null for the home screen. */
    var pendingScreen: Int?
        get() = prefs.getInt("pending_screen", 0).takeIf { it > 0 }
        set(id) = prefs.edit().apply { if (id == null) remove("pending_screen") else putInt("pending_screen", id) }.apply()

    /** A widget part way through being added, across the system's screens. */
    var pendingWidget: Int?
        get() = prefs.getInt("pending_widget", 0).takeIf { it > 0 }
        set(id) = prefs.edit().apply { if (id == null) remove("pending_widget") else putInt("pending_widget", id) }.apply()

    private val _widgetSize = MutableStateFlow(
        runCatching { WidgetSize.valueOf(prefs.getString("widget_size", null) ?: "") }.getOrDefault(WidgetSize.MEDIUM),
    )
    val widgetSize: StateFlow<WidgetSize> = _widgetSize.asStateFlow()

    fun setWidgetSize(size: WidgetSize) {
        _widgetSize.value = size
        prefs.edit().putString("widget_size", size.name).apply()
    }

    private val _showAlarm = MutableStateFlow(prefs.getBoolean("show_alarm", true))
    /** The next alarm, under the date (only when one is set). */
    val showAlarm: StateFlow<Boolean> = _showAlarm.asStateFlow()

    private val _showFavourites = MutableStateFlow(prefs.getBoolean("show_favourites", true))
    /** Your favourite apps, in the middle of the home screen. */
    val showFavourites: StateFlow<Boolean> = _showFavourites.asStateFlow()

    private val _favouriteStyle = MutableStateFlow(
        runCatching { FavouriteStyle.valueOf(prefs.getString("favourite_style", null) ?: "") }.getOrDefault(FavouriteStyle.ICONS),
    )
    val favouriteStyle: StateFlow<FavouriteStyle> = _favouriteStyle.asStateFlow()

    private val _simpleIcons = MutableStateFlow(prefs.getBoolean("simple_icons", false))
    /** Flat white icons for the Gildroid apps, instead of their colour ones. */
    val simpleIcons: StateFlow<Boolean> = _simpleIcons.asStateFlow()

    private val _showPhone = MutableStateFlow(prefs.getBoolean("show_phone", true))
    /** A phone button under the Gildroid apps. */
    val showPhone: StateFlow<Boolean> = _showPhone.asStateFlow()

    private val _browser = MutableStateFlow(prefs.getString("browser", null) ?: BROWSER_DEFAULT)
    /**
     * The browser button under the Gildroid apps: [BROWSER_OFF], [BROWSER_DEFAULT]
     * for the phone's default browser, or a browser's package name.
     */
    val browser: StateFlow<String> = _browser.asStateFlow()

    fun setShowPhone(enabled: Boolean) {
        _showPhone.value = enabled
        prefs.edit().putBoolean("show_phone", enabled).apply()
    }

    fun setBrowser(choice: String) {
        _browser.value = choice
        prefs.edit().putString("browser", choice).apply()
    }

    private val _showProgress = MutableStateFlow(prefs.getBoolean("show_progress", true))
    /** The progress page, a swipe to the left of the home screen: the Gildroid apps' streaks. */
    val showProgress: StateFlow<Boolean> = _showProgress.asStateFlow()

    fun setShowProgress(enabled: Boolean) {
        _showProgress.value = enabled
        prefs.edit().putBoolean("show_progress", enabled).apply()
    }

    private val _iconOrder = MutableStateFlow(prefs.getString("icon_order", null)?.split('\n')?.filter { it.isNotEmpty() })
    /** The order of the icons along the bottom (see [IconOrder]); null for the default. */
    val iconOrder: StateFlow<List<String>?> = _iconOrder.asStateFlow()

    fun setIconOrder(order: List<String>?) {
        _iconOrder.value = order
        prefs.edit().apply { if (order == null) remove("icon_order") else putString("icon_order", order.joinToString("\n")) }.apply()
    }

    private val _barApps = MutableStateFlow(BarApp.decode(prefs.getString("bar_apps", null)))
    /** Apps added to the shortcut bar, with their icons, in the order they were added. */
    val barApps: StateFlow<List<BarApp>> = _barApps.asStateFlow()

    /** Adds [app] to the bar, or changes its icon if it's there already. */
    fun putBarApp(app: BarApp) {
        val now = _barApps.value
        saveBarApps(if (now.any { it.key == app.key }) now.map { if (it.key == app.key) app else it } else now + app)
    }

    fun removeBarApp(key: String) = saveBarApps(_barApps.value.filterNot { it.key == key })

    private fun saveBarApps(apps: List<BarApp>) {
        _barApps.value = apps
        prefs.edit().putString("bar_apps", BarApp.encode(apps)).apply()
    }

    private val _barSpot = MutableStateFlow(BarSpot.parse(prefs.getString("bar_spot", null)))
    /** Where the phone, music and browser bar has been moved to; null for under the Gildroid apps. */
    val barSpot: StateFlow<BarSpot?> = _barSpot.asStateFlow()

    fun setBarSpot(spot: BarSpot?) {
        _barSpot.value = spot
        prefs.edit().apply { if (spot == null) remove("bar_spot") else putString("bar_spot", spot.toString()) }.apply()
    }

    private val _music = MutableStateFlow(prefs.getString("music", null) ?: MUSIC_DEFAULT)
    /**
     * The music button under the Gildroid apps: [MUSIC_OFF], [MUSIC_DEFAULT] for the
     * phone's default music app, or an app's key.
     */
    val music: StateFlow<String> = _music.asStateFlow()

    fun setMusic(choice: String) {
        _music.value = choice
        prefs.edit().putString("music", choice).apply()
    }

    private val _weatherApp = MutableStateFlow(prefs.getString("weather_app", null))
    /**
     * What tapping the weather opens: an app's key, [WEATHER_WEB] for a web search,
     * or null until the user has chosen (then the first tap asks).
     */
    val weatherApp: StateFlow<String?> = _weatherApp.asStateFlow()

    fun setWeatherApp(choice: String) {
        _weatherApp.value = choice
        prefs.edit().putString("weather_app", choice).apply()
    }

    private val _uiScale = MutableStateFlow(prefs.getFloat("ui_scale", 1f).coerceIn(MIN_SCALE, MAX_SCALE))
    /** How big everything is, against the phone's own display size: 1 is as the phone has it. */
    val uiScale: StateFlow<Float> = _uiScale.asStateFlow()

    fun setUiScale(scale: Float) {
        _uiScale.value = scale.coerceIn(MIN_SCALE, MAX_SCALE)
        prefs.edit().putFloat("ui_scale", _uiScale.value).apply()
    }

    private val _weather = MutableStateFlow(
        runCatching { WeatherSource.valueOf(prefs.getString("weather", null) ?: "") }.getOrDefault(WeatherSource.LOCATION),
    )
    val weather: StateFlow<WeatherSource> = _weather.asStateFlow()

    private val _tempUnit = MutableStateFlow(
        runCatching { TempUnit.valueOf(prefs.getString("temp_unit", null) ?: "") }.getOrDefault(TempUnit.AUTO),
    )
    val tempUnit: StateFlow<TempUnit> = _tempUnit.asStateFlow()

    private val _place = MutableStateFlow(readPlace())
    /** The place for [WeatherSource.CITY]. */
    val place: StateFlow<Place?> = _place.asStateFlow()

    private fun readPlace(): Place? {
        val name = prefs.getString("place_name", null) ?: return null
        val lat = prefs.getString("place_lat", null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString("place_lon", null)?.toDoubleOrNull() ?: return null
        return Place(name, lat, lon)
    }

    fun setShowAlarm(enabled: Boolean) {
        _showAlarm.value = enabled
        prefs.edit().putBoolean("show_alarm", enabled).apply()
    }

    fun setShowFavourites(enabled: Boolean) {
        _showFavourites.value = enabled
        prefs.edit().putBoolean("show_favourites", enabled).apply()
    }

    fun setFavouriteStyle(style: FavouriteStyle) {
        _favouriteStyle.value = style
        prefs.edit().putString("favourite_style", style.name).apply()
    }

    fun setSimpleIcons(enabled: Boolean) {
        _simpleIcons.value = enabled
        prefs.edit().putBoolean("simple_icons", enabled).apply()
    }

    fun setWeather(source: WeatherSource) {
        _weather.value = source
        prefs.edit().putString("weather", source.name).apply()
    }

    fun setTempUnit(unit: TempUnit) {
        _tempUnit.value = unit
        prefs.edit().putString("temp_unit", unit.name).apply()
    }

    fun setPlace(place: Place) {
        _place.value = place
        prefs.edit()
            .putString("place_name", place.name)
            .putString("place_lat", place.latitude.toString())
            .putString("place_lon", place.longitude.toString())
            .apply()
    }

    private val _columns = MutableStateFlow(prefs.getInt("columns", 4).coerceIn(MIN_COLUMNS, MAX_COLUMNS))
    /** Columns in the app drawer. */
    val columns: StateFlow<Int> = _columns.asStateFlow()

    private val _searchKeyboard = MutableStateFlow(prefs.getBoolean("search_keyboard", false))
    /** Open the keyboard whenever the app drawer opens, ready to search. */
    val searchKeyboard: StateFlow<Boolean> = _searchKeyboard.asStateFlow()

    private val _dock = MutableStateFlow(prefs.getString("dock", null)?.split('\n')?.filter { it.isNotEmpty() })
    /**
     * Your favourites on the home screen, in this order, as [Favourites] lines: app
     * keys, and groups. Null until first set up.
     */
    val dock: StateFlow<List<String>?> = _dock.asStateFlow()

    private val _drawerFavourites = MutableStateFlow(
        Favourites.decode(prefs.getString("drawer_favourites", null)?.split('\n').orEmpty()),
    )
    /** The apps and groups at the top of the app drawer, in this order. They're also in the full list below. */
    val drawerFavourites: StateFlow<List<Favourite>> = _drawerFavourites.asStateFlow()

    private val _hidden = MutableStateFlow(prefs.getStringSet("hidden", emptySet())!!.toSet())
    /** Keys of apps left out of the drawer. */
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun setDynamicColor(enabled: Boolean) {
        _dynamicColor.value = enabled
        prefs.edit().putBoolean("dynamic_color", enabled).apply()
    }

    fun setShowWord(enabled: Boolean) {
        _showWord.value = enabled
        prefs.edit().putBoolean("show_word", enabled).apply()
    }

    fun setShowFamily(enabled: Boolean) {
        _showFamily.value = enabled
        prefs.edit().putBoolean("show_family", enabled).apply()
    }

    fun setColumns(columns: Int) {
        _columns.value = columns.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
        prefs.edit().putInt("columns", _columns.value).apply()
    }

    fun setSearchKeyboard(enabled: Boolean) {
        _searchKeyboard.value = enabled
        prefs.edit().putBoolean("search_keyboard", enabled).apply()
    }

    fun setDock(keys: List<String>) = updateDock { keys.map(Favourite::App) }

    /** The home screen's favourites: apps, and groups of apps. */
    fun dockFavourites(): List<Favourite> = Favourites.decode(_dock.value.orEmpty())

    /** Changes the home screen's favourites, with the functions in [Favourites]. At most [MAX_DOCK]. */
    fun updateDock(change: (List<Favourite>) -> List<Favourite>) {
        val value = Favourites.encode(change(dockFavourites()).distinctBy { it.id }.take(MAX_DOCK))
        _dock.value = value
        prefs.edit().putString("dock", value.joinToString("\n")).apply()
    }

    fun addToDock(key: String) = updateDock { if (it.size < MAX_DOCK) Favourites.add(it, key) else it }

    fun removeFromDock(key: String) = updateDock { Favourites.remove(it, key) }

    /** Changes the drawer favourites, with the functions in [Favourites]. */
    fun updateDrawerFavourites(change: (List<Favourite>) -> List<Favourite>) {
        val value = change(_drawerFavourites.value)
        _drawerFavourites.value = value
        prefs.edit().putString("drawer_favourites", Favourites.encode(value).joinToString("\n")).apply()
    }

    fun addDrawerFavourite(key: String) = updateDrawerFavourites { Favourites.add(it, key) }

    fun removeDrawerFavourite(key: String) = updateDrawerFavourites { Favourites.remove(it, key) }

    fun setHidden(key: String, hidden: Boolean) {
        _hidden.value = if (hidden) _hidden.value + key else _hidden.value - key
        prefs.edit().putStringSet("hidden", _hidden.value).apply()
    }

    companion object {
        const val MAX_DOCK = 8
        const val BROWSER_OFF = ""
        const val BROWSER_DEFAULT = "default"
        const val WEATHER_WEB = "web"
        const val MUSIC_OFF = "off"
        const val MUSIC_DEFAULT = "default"
        const val MIN_SCALE = 0.8f
        const val MAX_SCALE = 1.3f
        const val MIN_COLUMNS = 3
        const val MAX_COLUMNS = 6
    }
}
