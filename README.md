# Orbit Launcher

A lightweight Android home screen built around one Pixel Launcher feature: the app-drawer
search bar that searches the whole phone, and turns into a Google search when nothing on the
phone matches.

## What the search covers

Type in the drawer's search bar (or tap the search pill on the home screen) and results
appear as you type, in this order:

| Source | Examples | Needs |
|---|---|---|
| Calculator & conversions | `24*7`, `15% of 80`, `50 + 10%`, `sin(30°)`, `5 km to mi`, `100 f in c`, `2.5 kg в lb` | — |
| Apps | `maps`, `gm` → Google Maps, `ytm` → YouTube Music, `telegarm` (typo) → Telegram | — |
| App shortcuts | `new message`, `navigate home`, or an app's name shows its shortcuts | Orbit set as default home app |
| Contacts | name → open, call or message buttons | Contacts permission |
| Settings pages | `wifi`, `bluetooth`, `dark mode`, `battery`, `build number` | — |
| Files | photos, videos, music by name; PDFs/docs/downloads too with "All files access" | Media permission |
| Google | "Search Google for …" + live suggestions; leads the list when nothing local matched | Internet |

The keyboard's search key opens the top result; if nothing on the phone matched, it searches
Google (Google app if installed, otherwise your browser). Both are switchable in settings.

## Home screen

- Date at the top (tap → calendar), dock of 5 apps, search pill at the bottom.
- Swipe up anywhere → app drawer (follows your finger). Swipe down → notification shade.
- Drawer: suggested row (your most-opened apps), then A–Z. Long-press any app for its
  shortcuts, App info, Add to / Remove from dock, Uninstall.
- Long-press empty home space → Wallpaper & style, Home settings.
- Material You colours from your wallpaper; optional themed icons.

## Build & install

1. Open the `OrbitLauncher` folder in Android Studio (Ladybug or newer, any recent JDK 17+).
   Let Gradle sync; it downloads everything it needs.
2. Plug in your phone with USB debugging on and press **Run** — or from a terminal:
   ```
   ./gradlew assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```
3. Press Home and pick **Orbit**, or open **Orbit settings** → "Set Orbit as home app".
4. In Orbit settings, turn on Contacts and Files (grants permissions) and optionally
   "All files access" for documents.

Unit tests for the calculator, conversions and fuzzy matching: `./gradlew test`.

Targets compileSdk/targetSdk 36 and runs on Android 12+ (tested target: Android 17).
If Android Studio offers to upgrade the Android Gradle Plugin or Compose versions, that's safe.

## Limits worth knowing

- Pixel Launcher's search reads Google's private on-device index (AppSearch/"Toast"), which
  third-party launchers can't access. Orbit queries each source directly instead.
- App shortcuts are only available to the *default* home app — an Android rule.
- Currency conversion isn't done offline; `100 usd to amd` falls through to Google.
- Swipe-down-for-notifications uses a hidden Android API. If a future version blocks it the
  gesture just does nothing; turn it off in settings if you prefer.
- Google suggestions send what you type in the drawer to Google. Turn them off in settings
  and the "Search Google for …" row still works.

## Where things live

```
app/src/main/java/dev/orbit/launcher/
├── MainActivity.kt            home activity (HOME intent, back/home handling)
├── SettingsActivity.kt        Orbit settings screen
├── Actions.kt                 Google search, dial, open file/contact, etc.
├── data/
│   ├── AppRepository.kt       installed apps (incl. work profile), icons, shortcuts, dock
│   └── Prefs.kt               settings, dock, launch counts
├── search/
│   ├── SearchViewModel.kt     runs all sources as you type
│   ├── Matcher.kt             fuzzy scoring (prefix, initials, typos)
│   ├── Calculator.kt          expression evaluator
│   ├── UnitConverter.kt       unit conversions
│   ├── ContactsSearch.kt / FileSearch.kt / SettingsSearch.kt / WebSuggestions.kt
└── ui/
    ├── LauncherScreen.kt      home ↔ drawer gesture and state
    ├── HomeScreen.kt          date, dock, search pill
    ├── AppDrawer.kt           search bar + app grid
    ├── SearchResultsList.kt   result cards
    └── AppGridItem.kt, AppIcon.kt, LauncherController.kt, Theme.kt
```

To add a Settings page to search, add an `Entry(...)` in `SettingsSearch.kt`.
To use a different search engine, change the URL in `Actions.webSearch` and the
endpoint in `WebSuggestions.kt`.
