# Slate TV Icon Pack (Android TV / Google TV)

A minimal, flat modern Android TV & Google TV icon pack app project built from a single JSON catalog. Ships **two installable APK flavors** side-by-side:

| Flavor | App Name | Application ID | Format |
|---|---|---|---|
| `banners` (default) | **Slate TV Icons** | `dev.slatetv.iconpack` | `640×360` 16:9 widescreen banners (`xxxhdpi`) |
| `square` | **Slate TV Icons (Square)** | `dev.slatetv.iconpack.square` | `512×512` 1:1 square icons |

## Included Apps (52 icons, 84 component mappings)
- **Global Streaming (12)**: YouTube, Netflix, Prime Video, Disney+, Max, Apple TV+, Hulu, Peacock, Paramount+, Crunchyroll, Twitch, Tubi
- **Media & Servers (10)**: Plex, Jellyfin, Emby, Kodi, VLC, Stremio, SmartTube, Nova Video, TiviMate, Just Player
- **System & Utilities (11)**: Settings, Play Store, Files, TV Browser, Cast, Downloader, Send Files, LocalSend, Tailscale, Aerial Views, Live TV
- **Gaming & Music (10)**: Spotify, YT Music, Tidal, Apple Music, SoundCloud, Steam Link, RetroArch, Moonlight, GeForce NOW, PPSSPP
- **Indian OTT (9)**: JioHotstar, SonyLIV, ZEE5, MX Player, Sun NXT, JioTV+, Aha, Hoichoi, Discovery+

## Launcher Compatibility
Declares standard ADW / Nova / Apex / Go theme intent filters (`org.adw.launcher.THEMES`, `com.novalauncher.THEME`, `com.anddoes.launcher.THEME`, `com.gau.go.launcherex.theme`) plus `LEANBACK_LAUNCHER` and full Android 11+ `<queries>` (no `QUERY_ALL_PACKAGES` permission).

Includes generated `appfilter.xml` (in both `res/xml/` and `assets/`), `drawable.xml`, `theme_resources.xml`, and `res/values/icon_pack.xml` for maximum compatibility with **Projectivy Launcher**, **FLauncher**, **dumbtv home**, **Nova**, and other TV/Android launchers.

## Customize Icons & Background Style
Everything is driven by [`tools/catalog.json`](tools/catalog.json) and [`tools/glyphs.py`](tools/glyphs.py):

```bash
# Default flat dark slate cards (#141821)
python3 tools/generate_pack.py --style slate --only all

# Transparent cards (ideal when tinting cards inside Projectivy)
python3 tools/generate_pack.py --style transparent --only all

# Subtle brand-tinted flat dark cards
python3 tools/generate_pack.py --style tinted --only all

# Validate catalog, PNG dimensions, SVGs, branding & XMLs
python3 tools/validate.py
```

Master SVGs for every icon are exported to `assets/svg/banners/` and `assets/svg/square/`.

## Build & Sideload APKs
```bash
# Fast zero-network build using Android SDK tools (outputs to dist/)
bash tools/build_apks.sh

# Or build with Gradle / Android Studio
gradle assembleBannersDebug assembleSquareDebug

# Install via ADB on Android TV / Google TV
adb install -r dist/slate-tv-icons-banners-debug.apk
adb install -r dist/slate-tv-icons-square-debug.apk
```

### Apply in Projectivy Launcher
`Settings → Appearance → Cards → Icon Pack → Slate TV Icons`

## License
Licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE).
