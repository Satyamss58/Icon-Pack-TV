# Slate TV Icon Pack (Android TV / Google TV)

A minimal, flat modern Android TV & Google TV icon pack shipped as **one single unified APK** (`dev.slatetv.iconpack`) — bundling **65 custom transparent icons AND 65 transparent 16:9 banners** together with zero duplicate apps.

## What's New in v3.0.0
- **Single Unified APK (`dev.slatetv.iconpack`)**: removed the separate duplicate `.square` app! Both `16:9` Banners (`<name>.png`, `640×360`) and `1:1` Icons (`<name>_icon.png`, `512×512`) live inside one app.
- **Clean Transparent Artwork (no boxes, no double text)**: crisp floating glyphs look clean on both Home screens **and** frosted-glass `All apps` cards.
- **65 TV Apps** (added 13 apps spotted on real Android TVs: Xiaomi TV+, TizenTube, Nuvio, Morphe, Cx File Explorer, BrowseHere, Windows App, Play Games, StudioFeel TV, Universal Installer, Fast like a Fox, BB Racing, AndroidTVBluetooth).
- **Zero-UI Dual-Format Launcher API**:
  - Standard `res/xml/appfilter.xml` defaults to **16:9 Banners** for Projectivy, FLauncher, dumbtv home, Nova, and ADW.
  - Extra static XMLs: `res/xml/appfilter_banners.xml`, `res/xml/appfilter_icons.xml`, and dual-attribute `res/xml/tv_iconpack.xml`.
  - Exported background **`ContentProvider`**: `content://dev.slatetv.iconpack.provider/` (`/state`, `/banner/<pkg>`, `/icon/<pkg>`) + live broadcast `dev.slatetv.iconpack.ACTION_PACK_UPDATED`.
- **Settings → Default format to pass** (**Banner** default / Icon / Both) — controls compatible smart launchers live without opening the app UI.
- **Full v2.0.0 Suite Kept**: 3-section startup panel, individual per-app Banner/Icon swapper (mirrored to `Downloads/SlateTVIcons/`), pure-Java QR + local Wi-Fi phone uploader (`http://<TV-IP>:8765`), Google profile hook, ZIP Backup/Restore in `Downloads/`, live GitHub Releases updater, and Info screen.

## Smart Launcher Integration (No UI Launch Needed)
1. **Static XML**: read `res/xml/appfilter_banners.xml`, `res/xml/appfilter_icons.xml`, or `res/xml/tv_iconpack.xml` via `createPackageContext("dev.slatetv.iconpack", 0).getResources()`.
2. **Dynamic `ContentProvider`**:
   - Query `content://dev.slatetv.iconpack.provider/state` for JSON (`defaultFormat`, `bannerOverrides`, `iconOverrides`, and all 65 mappings).
   - Call `openFileDescriptor()` on `content://dev.slatetv.iconpack.provider/banner/<packageName>` or `.../icon/<packageName>` to stream the exact PNG (including custom QR-uploaded images!).
   - Listen for broadcast `dev.slatetv.iconpack.ACTION_PACK_UPDATED` to refresh live.

## Customize & Validate Locally
```bash
# Default transparent glyphs (clean on both Home & All apps glass cards)
python3 tools/generate_pack.py --style transparent

# Optional card styles
python3 tools/generate_pack.py --style slate
python3 tools/generate_pack.py --style tinted

# Validate catalog, PNG dimensions, SVGs & all XMLs
python3 tools/validate.py
```

## Build (GitHub Actions / Local)
Every push to `main` runs `.github/workflows/android.yml` to validate and build the APK artifact automatically. Every `v*` tag runs `.github/workflows/release.yml` to build and attach the APK to its GitHub Release.

```bash
# Optional local zero-network build
bash tools/build_apks.sh
adb install -r dist/slate-tv-icons-debug.apk
```

## License
Licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE).
