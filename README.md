# Orbit Launcher

A fast, private Android home screen built around one idea from Pixel phones: a single search
bar that finds **everything** on your phone, and turns into a web search when nothing matches.
Version 2.0 makes nearly every part of it customizable.

[License: GPL-3.0](LICENSE) · Android 12+ · No ads, accounts, analytics or tracking

## Search everything

| Source | Examples |
|---|---|
| Apps | `maps`, `gm` → Google Maps, `telegarm` (typo) → Telegram; learns which app you open for what you type |
| App shortcuts | `new message`, `navigate home` |
| Contacts | name → open, call or message |
| Every setting on the phone | `usb debugging`, `battery percentage`, `private dns` — opens the exact screen and highlights the row |
| Files | photos, videos, music; documents and downloads with "All files access" |
| Calculator & units | `24*7`, `15% of 80`, `5 km to mi`, `100 f in c` |
| Web | Google, DuckDuckGo, Bing, Brave, Startpage, Ecosia, Yandex or a custom engine, with suggestions |

A grey hint in the search box shows what Enter will open, like a browser's address bar.

## Make it yours

- **Designs**: Pixel, Glass, Minimal, Black, Bold, Classic, Playful, Terminal — one tap, then fine-tune
- **Colours**: from your wallpaper, 14 presets, or any colour; 9 Material You styles; light / dark / pure black; 3 contrast levels
- **Text**: 9 system fonts, text size
- **Icons**: 8 shapes, size, icon packs (Nova/ADW format), themed icons, labels
- **Home screen**: grid size, lock layout, clock & date styles, search bar shape/position/opacity/text, wallpaper dim, status bar
- **Bottom rows**: a frequent-apps row that adapts to your habits and the time of day, and an optional fixed row
- **App drawer**: columns, sorting, see-through with wallpaper blur, hidden and renamed apps, search bar at the bottom
- **Folders**: grow out of their icon, 3 styles, 3 colours, automatic names
- **Gestures**: swipe up/down, double tap, long press
- **Feel**: animation speed, vibration
- **Backup & restore** your whole setup as one file

## Build

```
./gradlew assembleDebug        # app/build/outputs/apk/debug/
./gradlew test                 # unit + UI tests on the JVM (Robolectric), no phone needed
```

Release builds are unsigned unless a `keystore.properties` file exists in the project root
(it is git-ignored):

```
storeFile=signing/orbit-release.p12
storePassword=…
keyAlias=orbit
keyPassword=…
```

## Project layout

```
app/src/main/java/dev/orbit/launcher/
├── data/        settings, app list, home layout & folders, icon packs, frequent apps, backup
├── search/      search sources, fuzzy matching, calculator, settings index
└── ui/          home screen, drawer, folders, theme, settings screens
fastlane/        F-Droid store listing
tools/           script that rebuilds the Settings-search table from AOSP source
```

## Privacy

Orbit has no analytics and no accounts. The only network requests are the web searches you start
and search suggestions as you type (sent to your chosen search engine; can be turned off in
Settings → Search).

## Licence

GPL-3.0-only. See [LICENSE](LICENSE) and [NOTICE](NOTICE) for third-party parts.
