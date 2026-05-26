# Photo Optimizer

An offline, privacy-first Android app for batch photo compression, EXIF metadata removal, and duplicate detection. Your photos never leave your device.

**Package:** `com.michael.photo.optimizer` · **Min SDK:** 24 · **Target SDK:** 36

## Features

- **Batch compression** — WebP (lossy or lossless), JPEG, or PNG with quality slider or target max file size
- **Before/after preview** — draggable split slider to compare results before saving
- **EXIF stripping** — remove GPS, camera, and timestamp metadata in one tap or as a standalone pass
- **Duplicate finder** — group same-size files and compare content hashes, then review and delete redundant copies
- **Flexible output** — keep originals intact; write optimized copies beside them or to a separate folder
- **Background processing** — larger batches run via WorkManager
- **Offline-first** — no account, no cloud uploads; processing uses local Android storage APIs only

## Screenshots

Play Store assets live in [`play-store/`](play-store/). Regenerate with:

```bash
bash ~/.cursor/skills/generate-app-assets/scripts/generate-app-icon.sh .
./gradlew generatePlayStoreAssets
bash ~/.cursor/skills/generate-app-assets/scripts/verify-play-store-assets.sh .
```

## Tech stack

- Kotlin · Jetpack Compose · Material 3
- Navigation Compose · ViewModel · DataStore Preferences
- WorkManager · ExifInterface
- Roborazzi + Robolectric for Play Store screenshot tests

## Prerequisites

- [Android Studio](https://developer.android.com/studio) (recommended) or JDK 11+ and the Android SDK
- Android device or emulator running API 24+

## Build and run

1. Clone the repository and open the project root in Android Studio.
2. Sync Gradle when prompted.
3. Run the **app** configuration on an emulator or physical device.

Debug builds use the bundled debug keystore. No API keys are required — all image processing runs on-device.

### Release build

Create `key.properties` in the project root:

```properties
storeFile=my-upload-key.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=upload
keyPassword=YOUR_KEY_PASSWORD
```

Then build a signed release bundle:

```bash
./gradlew bundleRelease
```

The AAB is written to `app/build/outputs/bundle/release/`.

Alternatively, set `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` environment variables instead of `key.properties`.

## Project structure

```
app/src/main/java/com/michael/photo/optimizer/
├── core/          Domain models, repositories, compression & EXIF utilities
├── feature/       Compose screens (picker, preview, processing, settings, duplicates)
├── worker/        WorkManager batch jobs
├── di/            Dependency wiring
└── ui/theme/      Material theme
play-store/        Store listing copy, icon, feature graphic, screenshots
```

## Tests

```bash
# Unit tests (screenshot tests excluded by default)
./gradlew testDebugUnitTest

# Play Store screenshot generation
./gradlew generatePlayStoreAssets
```

## Privacy

Photo Optimizer reads and writes photos only through storage permissions you grant. See the companion privacy policy site in [PhotoOptimizer-pv](https://github.com/michaelsam94/Photo-Optimizer) (sibling repo) for Play Store compliance.

## License

All rights reserved unless otherwise noted.
