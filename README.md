# Puppy Bounce

A 16-bit libGDX (Kotlin) arcade rescue game inspired by Dave Baskin's *Bouncing Babies* (1984 DOS / *Game & Watch: Fire*) and *Earthworm Jim 2* "Puppy Love" Part 1-3 (1995 SNES/PC), built with 100% original custom pixel art, original synthesized 16-bit music and SFX, and a 100% cute, non-destructive failure outcome.

## Heritage & Core Design

- **3-Column Parabolic Marshmallow Bouncing:** Snap Barnaby & Pip's Marshmallow Pillow across Columns 1, 2, and 3 (`x = 300, 500, 700`) to bounce leaping puppies from Barnaby's Treehouse Playroom windows into Mama Biscuit's Cozy Rescue Wagon.
- **100% Cute, Non-Destructive Failure Outcome ("Fluffy Flower Cushion + Cozy Naptime"):** Zero harm, splats, ghosts, or violence. Missed puppies land softly (`boing-yip!`) on oversized clover-and-dandelion flower cushions, giggle unharmed with tongue out and wagging tail, and curl up on HUD Nap Pillows (`5` in Arcade/Endless, `3` in Classic 1984) until cozy `NAPTIME! GREAT BOUNCING!`.
- **Three Rulesets:**
  - `ARCADE 16-BIT`: 5 scenic chapters x 3 waves (`15` stages), 4 puppy breeds (`Biscuit`, `Fluffy`, `Zoomie Corgi`, `Sleepy Pug`), Golden Squeaky Bone (`1.35x` wide marshmallow for `6.0 s`), `"WIDE AWAKE!"` zero-nap mercy bonus, and Rascal Raccoon's **Confetti Balloon** counter-volley rallies (`1..3` volleys).
  - `CLASSIC 1984`: Authentic 3-column *Bouncing Babies* pacing, strict marshmallow width, and `3` Nap Pillows.
  - `ENDLESS`: Continuous high-score mode cycling through all 5 backdrops with periodic Confetti Balloon rallies.
- **Mobile Touch Presets & Accessibility:** `3-Lane Tap` (default), `Direct Drag` (1:1 zero-inertia slide rail), and `Left / Right Buttons`, plus hardware keyboard (`1/2/3`, `Left/Right`, `A/D`, `P/Esc/Back`), Reduced Motion support, `>= 48 u` touch targets, and Option A dark-first HUD/modals.

## Screenshots (`Pixel_10`)

| Title & Mode Select | 15-Wave Chapter Select | Active Arcade Gameplay |
|---|---|---|
| ![Title](screenshots/01_title.png) | ![Chapters](screenshots/02_chapters.png) | ![Gameplay](screenshots/05_gameplay_arcade.png) |

| Cozy Naptime Over | How To Play | Settings & About |
|---|---|---|
| ![Naptime](screenshots/06_naptime_over.png) | ![How To Play](screenshots/07_how_to_play.png) | ![Settings](screenshots/03_settings.png) |

## Architecture

```text
puppy-bounce/
├── AGENTS.md
├── LICENSE                                  # MIT License
├── README.md
├── build.gradle.kts                         # AGP 9.5.2 (built-in Kotlin)
├── settings.gradle.kts
├── gradle/
│   ├── libs.versions.toml                   # libGDX 1.14.2, core-splashscreen 1.2.0
│   └── gradle-daemon-jvm.properties         # Toolchain pinned to JDK 21
├── scripts/
│   ├── process_sprites.py                   # Alpha-cut, interior cutout, despill, contact sheet
│   └── generate_audio.py                    # 5 original 16-bit WAV tracks + 20 SFX WAVs
└── app/
    ├── build.gradle.kts                     # targetSdk 36, copyAndroidNatives, 16 KB ELF packaging, R8
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml          # sensorLandscape, zero INTERNET permission
        │   ├── assets/                      # fonts/, images/, music/, sfx/, sprites/
        │   ├── res/                         # #0B1020 splash theme & adaptive launcher icon
        │   └── java/com/happypuppy/puppybounce/
        │       ├── AndroidLauncher.kt
        │       ├── PuppyBounceGdxGame.kt
        │       ├── sim/                     # 100% pure Kotlin (zero Android/libGDX imports)
        │       ├── render/
        │       ├── input/
        │       ├── audio/
        │       ├── ui/
        │       └── data/
        └── test/java/com/happypuppy/puppybounce/sim/
            ├── ArcPhysicsTest.kt
            ├── ConfettiRallyTest.kt
            ├── PuppyRescueAndNapTest.kt
            ├── SaveCodecTest.kt
            ├── ThemeContrastTest.kt
            └── WaveFairnessTest.kt
```

## Build, Test & Verify

```bash
# Run deterministic JVM unit tests (49 tests), lint, and R8 release APK build
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease

# Install & launch on Pixel_10 (explicit serial)
adb -s emulator-5564 install -r app/build/outputs/apk/release/app-release.apk
adb -s emulator-5564 shell am start -W -n com.happypuppy.puppybounce/.AndroidLauncher
```

## License

Licensed under the [MIT](LICENSE) License.
