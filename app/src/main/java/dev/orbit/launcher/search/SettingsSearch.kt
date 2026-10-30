package dev.orbit.launcher.search

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import dev.orbit.launcher.SettingsActivity

/**
 * Android doesn't let third-party launchers query the Settings app's own search index,
 * so this is a curated list of public Settings screens with the words people type for them.
 * Screens your ROM doesn't have are filtered out automatically.
 */
class SettingsSearch(private val context: Context) {

    private class Entry(val title: String, val keywords: List<String>, val actions: List<String>)

    private val entries = listOf(
        Entry("Wi-Fi", listOf("wifi", "wireless", "wlan", "hotspot"), listOf("android.settings.WIFI_SETTINGS")),
        Entry("Network & internet", listOf("internet", "network", "mobile data", "sim"), listOf("android.settings.WIRELESS_SETTINGS")),
        Entry("Mobile network", listOf("mobile data", "cellular", "roaming", "sim", "apn", "4g", "5g"), listOf("android.settings.DATA_ROAMING_SETTINGS", "android.settings.NETWORK_OPERATOR_SETTINGS")),
        Entry("Data usage", listOf("data saver", "data limit"), listOf("android.settings.DATA_USAGE_SETTINGS")),
        Entry("Airplane mode", listOf("flight mode", "airplane"), listOf("android.settings.AIRPLANE_MODE_SETTINGS")),
        Entry("VPN", listOf("vpn", "private dns"), listOf("android.settings.VPN_SETTINGS")),
        Entry("Bluetooth", listOf("bluetooth", "pair", "headphones", "connected devices"), listOf("android.settings.BLUETOOTH_SETTINGS")),
        Entry("NFC", listOf("nfc", "contactless", "tap to pay"), listOf("android.settings.NFC_SETTINGS")),
        Entry("Cast", listOf("cast", "screen mirroring", "chromecast"), listOf("android.settings.CAST_SETTINGS")),
        Entry("Display", listOf("brightness", "screen timeout", "font size", "refresh rate", "screen"), listOf("android.settings.DISPLAY_SETTINGS")),
        Entry("Dark theme", listOf("dark mode", "night mode", "theme"), listOf("android.settings.DARK_THEME_SETTINGS", "android.settings.DISPLAY_SETTINGS")),
        Entry("Night Light", listOf("blue light", "eye comfort", "night light"), listOf("android.settings.NIGHT_DISPLAY_SETTINGS")),
        Entry("Wallpaper & style", listOf("wallpaper", "background", "colors", "theme", "icons"), listOf("android.intent.action.SET_WALLPAPER")),
        Entry("Sound & vibration", listOf("volume", "ringtone", "vibration", "sound", "mute"), listOf("android.settings.SOUND_SETTINGS")),
        Entry("Do Not Disturb", listOf("dnd", "silence", "modes", "focus"), listOf("android.settings.ZEN_MODE_SETTINGS", "android.settings.ZEN_MODE_PRIORITY_SETTINGS")),
        Entry("Notifications", listOf("notification", "alerts", "badges"), listOf("android.settings.NOTIFICATION_SETTINGS", "android.settings.ALL_APPS_NOTIFICATION_SETTINGS")),
        Entry("Battery", listOf("battery", "power", "charging", "battery usage"), listOf("android.intent.action.POWER_USAGE_SUMMARY", "android.settings.BATTERY_SAVER_SETTINGS")),
        Entry("Battery Saver", listOf("power saving", "battery saver", "low power"), listOf("android.settings.BATTERY_SAVER_SETTINGS")),
        Entry("Storage", listOf("storage", "free up space", "memory", "disk"), listOf("android.settings.INTERNAL_STORAGE_SETTINGS")),
        Entry("Apps", listOf("applications", "app info", "uninstall", "permissions"), listOf("android.settings.MANAGE_APPLICATIONS_SETTINGS")),
        Entry("Default apps", listOf("default browser", "default apps", "home app", "launcher"), listOf("android.settings.MANAGE_DEFAULT_APPS_SETTINGS")),
        Entry("Home app", listOf("launcher", "default home"), listOf("android.settings.HOME_SETTINGS")),
        Entry("Location", listOf("gps", "location"), listOf("android.settings.LOCATION_SOURCE_SETTINGS")),
        Entry("Security", listOf("lock screen", "fingerprint", "face unlock", "pin", "password", "screen lock"), listOf("android.settings.SECURITY_SETTINGS")),
        Entry("Privacy", listOf("permission manager", "privacy", "camera access", "microphone access"), listOf("android.settings.PRIVACY_SETTINGS")),
        Entry("Accessibility", listOf("talkback", "magnification", "a11y", "accessibility"), listOf("android.settings.ACCESSIBILITY_SETTINGS")),
        Entry("Languages", listOf("language", "locale", "region"), listOf("android.settings.LOCALE_SETTINGS")),
        Entry("Keyboard", listOf("keyboard", "input method", "gboard", "on-screen keyboard"), listOf("android.settings.INPUT_METHOD_SETTINGS")),
        Entry("Date & time", listOf("time zone", "clock", "date", "time"), listOf("android.settings.DATE_SETTINGS")),
        Entry("Accounts", listOf("accounts", "sync", "google account", "passwords"), listOf("android.settings.SYNC_SETTINGS")),
        Entry("Users", listOf("multiple users", "guest", "users"), listOf("android.settings.USER_SETTINGS")),
        Entry("Developer options", listOf("developer", "usb debugging", "adb", "animation scale"), listOf("android.settings.APPLICATION_DEVELOPMENT_SETTINGS")),
        Entry("About phone", listOf("android version", "build number", "model", "imei", "device name", "about"), listOf("android.settings.DEVICE_INFO_SETTINGS")),
        Entry("System update", listOf("update", "software update", "ota"), listOf("android.settings.SYSTEM_UPDATE_SETTINGS")),
        Entry("Settings", listOf("settings", "preferences"), listOf("android.settings.SETTINGS")),
    )

    @Volatile private var resolved: List<Pair<Entry, Intent>>? = null

    private fun resolvedEntries(): List<Pair<Entry, Intent>> {
        resolved?.let { return it }
        val pm = context.packageManager
        val list = entries.mapNotNull { e ->
            e.actions.firstNotNullOfOrNull { action ->
                val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null) e to intent else null
            }
        } + (Entry("Orbit launcher settings", listOf("launcher settings", "orbit", "home screen settings"), emptyList()) to
            Intent().setComponent(ComponentName(context, SettingsActivity::class.java)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        resolved = list
        return list
    }

    /** Call off the main thread (the first call resolves intents). */
    fun search(query: String, limit: Int = 3): List<SettingHit> {
        if (query.length < 2) return emptyList()
        return resolvedEntries()
            .map { (e, intent) ->
                val score = maxOf(Matcher.score(query, e.title), (e.keywords.maxOfOrNull { Matcher.score(query, it) } ?: 0) - 50)
                Triple(e, intent, score)
            }
            .filter { it.third >= 400 }
            .sortedByDescending { it.third }
            .take(limit)
            .map { (e, intent, _) -> SettingHit(e.title, intent) }
    }
}
