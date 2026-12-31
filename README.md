# Slate TV Icon Pack (Android TV / Google TV)

A minimal, flat modern Android TV & Google TV icon pack built as a **2-APK architecture**:

1. **Manager App (`dev.slatetv.iconpack` — visible on TV Home / app drawer)**
   - Lightweight UI for configuring Basic Pack ON/OFF toggles, swapping individual app icons/banners, QR + Wi-Fi phone uploads, Custom Library (`Downloads/SlateTVIcons/`), Backup/Restore, Info, and separate in-app updates.
   - Keeps all user settings, overrides, and custom uploads completely decoupled from icon pack updates.
   - Supports discovering **multiple** installed Slate TV Icon Pack APKs dynamically via `dev.slatetv.iconpack.ICON_PACK`.
2. **Icon Pack APK (`dev.slatetv.iconpack.pack` — hidden from TV app drawer)**
   - Bundles the **65 custom transparent 16:9 banners** (`<name>.png`, `640×360`) and **65 transparent 1:1 icons** (`<name>_icon.png`, `512×512`) plus all launcher XMLs (`appfilter.xml`, `appfilter_banners.xml`, `appfilter_icons.xml`, `tv_iconpack.xml`, `drawable.xml`, `theme_resources.xml`).
   - Has **no** `LAUNCHER` or `LEANBACK_LAUNCHER` activity so it never clutters the TV Home screen or app drawer.
   - Discovered directly by TV launchers (Projectivy, FLauncher, dumbtv home, Nova, ADW) and by the Manager app.
   - Can be updated independently whenever new icons or packs are added.

## What's New in v4.0.0
- **2-APK Split**:
  - `slate-tv-manager-v4.0.0.apk` (`dev.slatetv.iconpack`) — visible Manager app.
  - `slate-tv-pack-v4.0.0.apk` (`dev.slatetv.iconpack.pack`) — hidden updatable Icon Pack APK.
- **Multi-Pack Discovery**: Manager automatically discovers any installed APK advertising `dev.slatetv.iconpack.ICON_PACK` (with a built-in **Switch Pack** button when more than one pack is installed).
- **Separate Direct In-App Updates**:
  - **Settings → Update**: checks, downloads, and directly launches the Android installer for the **Manager APK**.
  - **Settings → Update icon pack**: checks, downloads, and directly launches the Android installer for the **Icon Pack APK** (works with both `v*` full releases and `pack-v*` pack-only releases).
  - Removed GitHub browser redirect buttons from the update flow; uses explicit URI permission grants with `ACTION_INSTALL_PACKAGE` fallback for Android TV compatibility.
- **Independent Pack-Only Releases**: Pushing a `pack-v*` tag builds and attaches only `slate-tv-pack-<tag>.apk`.

## Smart Launcher Integration (No UI Launch Needed)
1. **Static XML (in `dev.slatetv.iconpack.pack`)**: read `res/xml/appfilter_banners.xml`, `res/xml/appfilter_icons.xml`, or `res/xml/tv_iconpack.xml` via `createPackageContext("dev.slatetv.iconpack.pack", 0).getResources()`.
2. **Dynamic `ContentProvider` (in `dev.slatetv.iconpack`)**:
   - Query `content://dev.slatetv.iconpack.provider/state` for JSON (`installedPacks`, `activePack`, `defaultFormat`, `bannerOverrides`, `iconOverrides`, `disabledBasic`, and active pack items).
   - Call `openFileDescriptor()` on `content://dev.slatetv.iconpack.provider/banner/<packageName>` or `.../icon/<packageName>` to stream the exact PNG (including custom QR-uploaded images and pack APK resources).
   - Listen for broadcast `dev.slatetv.iconpack.ACTION_PACK_UPDATED` to refresh live.

## Customize & Validate Locally
```bash
# Regenerate pack assets into pack/src/main/ (and branding into both app/ and pack/)
python3 tools/generate_pack.py --style transparent

# Validate catalog, PNG dimensions, SVGs, XMLs & 2-APK manifest contracts
python3 tools/validate.py
```

## Build (GitHub Actions / Local)
Every push to `main` runs `.github/workflows/android.yml` to validate and build both APKs.
- Push a `v*` tag (e.g. `v4.0.0`) to release **both** `slate-tv-manager-<tag>.apk` and `slate-tv-pack-<tag>.apk`.
- Push a `pack-v*` tag (e.g. `pack-v4.1.0`) to release **only** `slate-tv-pack-<tag>.apk` when adding new icons.

```bash
# Optional local zero-network build
chmod +x tools/build_apks.sh
bash tools/build_apks.sh                # builds both APKs
bash tools/build_apks.sh --manager-only # builds Manager APK only
bash tools/build_apks.sh --pack-only    # builds Icon Pack APK only

adb install -r dist/slate-tv-manager-debug.apk
adb install -r dist/slate-tv-pack-debug.apk
```

## License
Licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE).
