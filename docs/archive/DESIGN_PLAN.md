# Puppy Bounce - 16-Bit Bouncing Babies & Earthworm Jim 2 (Puppy Love) Spiritual Successor Design & Implementation Plan

## 1. Research Summary & Mobile Adaptation (*Bouncing Babies* 1984 + *Earthworm Jim 2: Puppy Love* 1995)

### 1.1 *Bouncing Babies* (1984, IBM PC / MS-DOS by Dave Baskin)
*Bouncing Babies* is a 1984 MS-DOS arcade action game written by **Dave Baskin** for the original IBM PC (4-color CGA graphics and PC speaker beeps), serving as a direct PC adaptation of Nintendo's 1980 *Game & Watch: Fire* LCD handheld:
- **Core Premise & Layout:** A multi-story building on the left side of the screen is in flames while babies tumble out of upper windows. The player controls a two-man firefighting team holding a stretcher/trampoline across the bottom to bounce each baby across the screen into an ambulance parked on the right.
- **Discrete 3-Column Catching & 3-Bounce Arc:** Rather than continuous slippery horizontal motion, the stretcher snaps across **3 discrete horizontal columns** (`Left`, `Center`, `Right`). Every rescued baby requires **3 distinct bounces** (Column 1 -> Column 2 -> Column 3 -> Ambulance) along predictable parabolic arcs.
- **Controls & High-Speed Mastery:** Supported both Left/Right arrow stepping and direct number-key jumping (`1`, `2`, `3`), allowing skilled players to snap straight from Column 1 to Column 3 without passing slowly through Column 2 when juggling multiple babies at once.
- **Scoring & Escalation:** Points are awarded on every bounce and upon landing in the ambulance. Later waves drop babies faster and overlap multiple mid-air trajectories simultaneously so the player must read arc phases across all 3 columns.
- **Historical Timing Pitfall:** Coded without CPU delay loops for 4.77 MHz 8086/8088 PCs, *Bouncing Babies* runs unplayably fast on modern hardware unless throttled (e.g., ~250 DOSBox cycles). **Puppy Bounce** avoids this completely with a deterministic `60 Hz` fixed-timestep physics accumulator (`dt` clamped `<= 0.05f`, max `4` substeps).

### 1.2 *Earthworm Jim 2* - "Puppy Love" Part 1, 2 & 3 (1995, SNES / Genesis / PC)
"Puppy Love" (appearing as **Part 1**, **Part 2**, and **Part 3** across the campaign; 3 rounds on Easy, 4 on Normal, 5 on Difficult) evolved the *Fire* / *Bouncing Babies* formula with 16-bit personality, parallax scenery, and a counter-volley twist:
- **Core Premise & Marshmallow O' Love:** Antagonist **Psy-Crow** tosses **Peter Puppy's** puppies out of a high-altitude tower on the left. **Earthworm Jim** runs horizontally below holding a giant **Marshmallow o' Love** trampoline to bounce each puppy across multi-hop arcs into Peter Puppy's house on the right.
- **The Bomb Counter-Volley Twist:** Mixed into the stream of puppies, Psy-Crow drops ticking bombs. If Jim bounces a bomb across to Peter Puppy on the right, Peter catches it and hurls it back up at Psy-Crow's tower to deal damage and finish the round (in Part 2 and Part 3, Psy-Crow even bats bombs back down for tense multi-volley rallies).
- **Audio & Platform Heritage:** Set to an upbeat Italian medley blending **Tarantella Napoletana** and Luigi Denza's **Funiculi, Funicula** (1880, Public Domain). The SNES version showcased crisp SPC700 16-bit chiptune arrangement and line-scrolling pseudo-3D parallax depth, while the PC CD-ROM port featured richer studio audio tracks alongside the same core bouncing loop.
- **Identified Control Pitfall:** Unlike *Bouncing Babies*' crisp 3-position snap, *Puppy Love*'s continuous horizontal movement was notoriously momentum-heavy and slippery, causing players to overshoot micro-adjustments and drop puppies while trying to settle under an arc.
- **Failure Outcome Explicitly Replaced:** Both *Bouncing Babies* (pavement impact) and *Puppy Love* (cartoon splats, floating wailing ghosts, and an enraged monster Peter Puppy pummeling Jim) relied on dark/violent failure humor. **Puppy Bounce** explicitly eliminates every form of harm, splatting, death, ghost, or monster violence in favor of a 100% cozy, non-destructive outcome.

### 1.3 Cute, Non-Destructive Failure Design (Zero Harm, Zero Splat, Zero Death)
**Puppy Bounce** treats every missed bounce as an adorable playground tumble where **nothing and nobody is hurt, splattered, scared, or dies**:

- **Recommended Default - "Fluffy Flower Cushion + Cozy Naptime":**
  - The entire meadow ground beneath the bounce columns is lined with oversized, soft clover-and-dandelion flower cushions.
  - When a puppy misses the marshmallow, it lands softly (`boing-yip!`) into a fluffy flower cushion with a puff of golden dandelion seeds and heart sparkles, shakes its ears with a goofy happy grin and wagging tail, and curls up on one of the **Nap Pillows** (or scampers joyfully back toward the treehouse steps after a quick stretch).
  - The HUD tracks **Nap Pillows** (`5` in `ARCADE 16-BIT`, `3` in `CLASSIC 1984`) instead of deaths or broken hearts. Each missed bounce fills one pillow with a snoozing puppy sprite and gentle floating `Zzz` bubbles.
  - When all Nap Pillows are filled, the game transitions gently to **`NAPTIME! GREAT BOUNCING!`** (instead of a harsh Game Over), showing all the tucked-in puppies snoozing peacefully together under a cozy blanket while celebrating your score and rescues.
- **Two Alternative Cute Failure Options (Documented for Easy Swap Before Implementation):**
  - **Option B - Polka-Dot Umbrella / Balloon Parachute Float-Back:** A missed puppy automatically pops a cheerful polka-dot umbrella just above the grass, giggles mid-float, and drifts gently back up to the treehouse balcony for another bounce turn (tracks "Sleepy Floats" in the HUD).
  - **Option C - Soapy Kiddie Pool Splish-Splash & Towel Time:** A shallow, bubbly kiddie pool sits under the meadow; a missed puppy lands with a playful water splash, shakes soap bubbles off its fur with its tongue out, and trots to a warm towel basket (tracks "Towel Pups" in the HUD).

### 1.4 Mobile Touch UX Challenges & Concrete Solutions

| Mobile UX Friction Point | Root Cause on Phones | Puppy Bounce Mobile Solution |
|---|---|---|
| **Slippery Overshoot** | Momentum-heavy horizontal physics (like *Puppy Love*) cause fingers on glass to slide past catch spots during rapid drops. | **3-LANE TAP Default + Zero-Slip Drag:** `3-LANE TAP` snaps instantly between Columns 1, 2, and 3 (matching *Bouncing Babies* keys `1/2/3`). Optional `DIRECT DRAG` uses 1:1 zero-inertia finger tracking with subtle column-center magnets; `LEFT / RIGHT BUTTONS` also supported. |
| **Impossible Simultaneous Landings** | Pure random spawning can drop two puppies into distant columns at the exact same millisecond. | **Deterministic `WaveScheduler` Separation:** Computes exact landing timestamps `(t1, t2, t3)` before spawning and enforces `>= 0.52 s` (`ARCADE 16-BIT`) or `>= 0.38 s` (`CLASSIC 1984`) cross-column gap, verified by `WaveFairnessTest.kt`. |
| **Vertical Depth & Arc Timing** | Smaller phone viewports make it hard to judge which descending puppy reaches catch height first. | **Ground Cushion Target Rings & Height Pulse:** Glowing target rings on the flower cushions shrink and brighten as a puppy approaches catch height (`y = 112..148`), plus subtle dotted arc preview cues. |
| **Muted Transit Play** | Players often play muted in public without audio cues for bounces or incoming confetti balloons. | **Visual Bounce & Cushion Juice:** Squash-and-stretch marshmallow recoil, floating `+pts` / `xCombo` popups, distinct starburst trail for Confetti Balloons, dandelion puff on cushion landings, and optional haptics. |
| **Thumb Reachability in Landscape** | Reaching high onto the playfield blocks descending puppies with thumbs. | **Dedicated Bottom Control Rail (`y = 0..64`):** Full lower-edge tap zones for Columns 1, 2, and 3 (`>= 300 u` wide each, `64 u` tall) keep thumbs completely below the meadow cushions (`y = 64..92`) and bounce line (`y = 112`). |

---

## 2. Project Identity, Recommended Decisions & Toolchain

### 2.1 Explicit Answers to Ticket #74 Open Questions
1. **Kanban Board, Project & Column:** Created on the default **`android`** Kanban board in the **`backlog`** column, targeting project directory `/Users/guy/dev/android/games/puppy-bounce/`.
2. **Subject, Starting Location & Ending Location:** Playful **puppies** (4 original breeds: **Biscuit** golden pup, **Fluffy Cloud** white Samoyed pup, **Zoomie** Corgi pup, and **Sleepy** Pug) leaping joyfully out of **Barnaby's Treehouse Playroom windows** on the left (`x = 128`, 3 window tiers), bounced across **3 meadow marshmallow stations** (`x = 300, 500, 700`) held by **Barnaby & Pip** with the **Marshmallow Pillow**, and tucked safely into **Mama Biscuit's Cozy Rescue Wagon** on the right (`x = 855, y = 148`).
3. **Cute, Non-Destructive Failure Behavior:** **Fluffy Flower Cushion + Cozy Naptime** (missed pups boing softly onto dandelion cushions, giggle with zero harm, and curl up on HUD Nap Pillows until cozy `NAPTIME!`; Options B and C are documented in Section 1.3 if a swap is desired before moving the ticket to `ready`).
4. **Target Platform & Repository:** Android (`minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`), Kotlin + **libGDX `1.14.2`**, new standalone repository at `/Users/guy/dev/android/games/puppy-bounce/` (`com.happypuppy.puppybounce`).

### 2.2 Identity, Dual Rulesets & Toolchain Contract
- **Title:** Puppy Bounce
- **Repository Directory:** `/Users/guy/dev/android/games/puppy-bounce/`
- **Package ID:** `com.happypuppy.puppybounce` (`cicd/apps.json` alias: `puppybounce`)
- **Engine & Language:** libGDX `1.14.2` (Kotlin, JVM `17` target)
- **Dual Rulesets (`ARCADE 16-BIT` Default vs `CLASSIC 1984` + `ENDLESS`):**
  - **`ARCADE 16-BIT`:** 5 scenic 16-bit chapters x 3 waves (**15 handcrafted waves**), `5` Nap Pillows, 4 puppy breeds with distinct buoyant hop arcs, **Rascal Raccoon's Confetti Balloon** counter-volley twist (bounce the sparkly balloon to Mama Biscuit on the right so she bats it back to Rascal's treehouse for a rainbow confetti wave clear, escalating to 2-3 volley rallies in Chapters 3-5), **Golden Squeaky Bone** pickup (`1.35x` wide marshmallow for `6.0 s`), `+10 u` edge scoop forgiveness, and `x1..x5` combo streaks.
  - **`CLASSIC 1984`:** Authentic *Bouncing Babies* / *Game & Watch: Fire* 3-column rhythm, `3` Nap Pillows, strict column-width catch box, single golden puppy type from 3 treehouse windows, and endless escalating multi-drop survival.
  - **`ENDLESS MEADOW`:** Unlocked from the Title menu alongside Arcade/Classic for continuous high-score runs mixing all 4 breeds, Golden Squeaky Bones, and periodic Confetti Balloon rallies.
- **Viewport & Layout (`sensorLandscape`):** `ExtendViewport(960f, 540f)` Y-up with cover-aspect backdrops:
  - `y = 488..540` (`52 u`): Option A Top HUD Bar (inset clear of display cutouts).
  - `y = 92..484`: Gameplay sky, Treehouse Playroom (left), Cozy Rescue Wagon (right), and 3 parabolic bounce arcs.
  - `y = 64..92`: Fluffy Flower Cushion meadow floor with column target rings.
  - `y = 0..64`: Dedicated bottom touch deck (Columns 1 / 2 / 3 tap zones or drag track / Left-Right buttons).
- **Build & Google Play Compliance:**
  - Gradle `9.9.2`, AGP `9.5.2` (built-in Kotlin; do not apply `org.jetbrains.kotlin.android`), Gradle daemon pinned to JDK 21 via `gradle/gradle-daemon-jvm.properties`.
  - `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36` (enforced via `androidComponents` release variant policy gate).
  - `abiFilters += listOf("arm64-v8a", "x86_64")`.
  - Extract `natives-arm64-v8a` and `natives-x86_64` `.so` files into git-ignored `app/src/main/jniLibs/` via `:app:copyAndroidNatives`, with `packaging.jniLibs.useLegacyPackaging = false` for 16 KB ELF alignment.
  - Release build: `isMinifyEnabled = true`, `isShrinkResources = true`, explicit `app/proguard-rules.pro` keeping `com.badlogic.gdx.**` and native methods, `ndk.debugSymbolLevel = "SYMBOL_TABLE"`.
  - Zero `INTERNET` permission in `AndroidManifest.xml` (100% offline-first, no ads, no telemetry).
  - Dependencies: `androidx.core:core-splashscreen:1.2.0`, `com.badlogicgames.gdx:gdx:1.14.2`, `com.badlogicgames.gdx:gdx-backend-android:1.14.2`, `junit:junit:4.13.2`.
  - Workspace compliance: MIT `LICENSE` (`Copyright (c) 2026 guyguy2`), `AGENTS.md` + `CLAUDE.md -> AGENTS.md` symlink, and shared skills synced via `bash /Users/guy/dev/android/android-hub/scripts/sync-skills.sh --repo /Users/guy/dev/android/games/puppy-bounce`.
- **Reference Templates:**
  - `/Users/guy/dev/android/games/carrier-fury/` (Gradle `9.9.2` / AGP `9.5.2` / JDK 21 / `libGDX 1.14.2` / R8 / splash / Option A UI patterns)
  - `/Users/guy/dev/android/games/pond-hopper/` (pure-Kotlin fairness test suite, selectable touch control presets, Option A HUD)
  - `/Users/guy/dev/android/games/root-beer-rush/` (16-bit `#FF00FF` sprite alpha-cut + normalized `.wav` audio pipeline)
  - `/Users/guy/dev/android/games/common_ui/STANDARDS.md`, `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md`, `/Users/guy/dev/android/games/common_ui/libgdx/LIBGDX_GUIDE.md`
- **Canonical Emulator:** `Pixel_10` on `emulator-5564` (always pass `-s emulator-5564`, use `-read-only` for parallel instances, never use bare `adb`, never install test builds on physical phones).

---

## 3. Pure-Kotlin Simulation Architecture (`sim/`)

All arc physics, wave scheduling, puppy breeds, Confetti Balloon rallies, flower-cushion nap outcomes, chapter progression, and save serialization live in 100% pure Kotlin under `app/src/main/java/com/happypuppy/puppybounce/sim/` with zero `android.*` or `com.badlogic.gdx.*` imports so `./gradlew :app:testDebugUnitTest` runs deterministically on the JVM in under a second.

### 3.1 Fixed-Timestep Loop & Parabolic Arc Math (`BounceEngine.kt`, `ArcPhysics.kt`)
- **Fixed Step:** `STEP = 1f / 60f` (`60 Hz`), `dt` clamped at `<= 0.05f`, max `4` substeps per frame.
- **Deterministic PRNG:** Pure-Kotlin `SplitMix64` for window selection, breed mixes, and bonus pickup timing.
- **Canonical World Stations (Virtual `960 x 540` Y-up):**
  - **Treehouse Launch Windows (Left):** `x = 128f`, three window sills at `y = 390f` (Top Loft), `y = 320f` (Middle Playroom), `y = 250f` (Lower Porch).
  - **Bounce Columns (`0, 1, 2`):** Centers at `COL_X = floatArrayOf(300f, 500f, 700f)`, marshmallow catch height `CATCH_Y = 112f`, flower cushion surface `CUSHION_Y = 76f`.
  - **Cozy Rescue Wagon (Right):** Landing basket at `GOAL_X = 855f`, `GOAL_Y = 148f`.
- **Exact Deterministic Arcs (`ArcPhysics.kt`):**
  - Instead of ad-hoc bounce velocities that can drift off-column, each hop from `(startX, startY)` to `(endX, endY)` solves an exact parabolic trajectory over duration `hopDuration` under constant virtual gravity `GRAVITY = -980f`:
    - `vx = (endX - startX) / hopDuration`
    - `vy0 = (endY - startY - 0.5f * GRAVITY * hopDuration * hopDuration) / hopDuration`
  - This guarantees that every successfully bounced puppy or Confetti Balloon arcs crisply into the center of the next bounce column (or into Mama Biscuit's Rescue Wagon after Column 3) with smooth apex hang-time.
- **Marshmallow Catch Box & Forgiveness:**
  - Base marshmallow width: `112 u` (`+/- 56 u` around active column center, expanded to `+/- 76 u` when `GOLDEN_BONE` buff is active for `6.0 s`, or `+/- 46 u` in `CLASSIC 1984`).
  - Vertical catch window: `y in 98f..136f` while `vy < 0f` (descending onto the pillow).
  - Edge-scoop polish: catches within the outer `12 u` (`ARCADE 16-BIT`) trigger a cheerful `"NICE SAVE!"` mini-sparkle and smoothly center the next hop onto the next column.

### 3.2 Puppy Breeds, Confetti Balloon Rallies & Non-Destructive Cushion Outcome
- **4 Puppy Breeds (`PuppyBreed`):**
  1. `BISCUIT` (Golden Puppy): Balanced standard hop duration (`1.00x` speed scale), `+10` pts/bounce, `+100` wagon rescue.
  2. `FLUFFY` (White Samoyed): Extra floaty, higher loft arcs (`1.18x` hop duration), `+15` pts/bounce, `+120` rescue.
  3. `CORGI` (Zoomie Corgi): Peppy, brisk low-arc hops (`0.82x` hop duration), `+20` pts/bounce, `+150` rescue.
  4. `PUG` (Sleepy Pug): Cheerful chubby bounce (`0.95x` hop duration) that adds `+1` bonus meter charge toward a **Golden Squeaky Bone** drop.
- **Confetti Balloon Counter-Volley (`BalloonState`):**
  - Near the end of each `ARCADE 16-BIT` wave (after the target number of puppies are safely in the wagon), **Rascal Raccoon** playfully tosses a giant **Confetti Balloon** from the treehouse.
  - Bouncing the balloon across Columns 1 -> 2 -> 3 delivers it to **Mama Biscuit**, who happily bats it back toward Rascal's treehouse (`MAMA_BAT`).
  - In Chapters 1-2, the balloon pops cleanly against Rascal's balcony in a shower of rainbow confetti (`RASCAL_POP`, `+300` bonus, instant wave clear). In Chapters 3-5, Rascal playfully bats it back once or twice (`RALLY_RETURN`, `1..2` return volleys) before it bursts in a giant celebration!
  - If the balloon misses the marshmallow, it simply **floats harmlessly onto a flower cushion and pops into confetti** with zero penalty (`0` Nap Pillows consumed); Rascal chuckles and tosses another one after `1.2 s` so the wave always resolves joyfully.
- **Zero-Harm Cushion Miss State Machine (`CushionEvent`):**
  - If a puppy descends past `y < 96f` without meeting the marshmallow:
    1. `BOING_CUSHION` (`0.35 s`): Puppy sinks `10 u` into the giant clover-and-flower cushion, compressing and springing back with a puff of dandelion fluff and musical `"boing-yip!"`.
    2. `GIGGLE_SHAKE` (`0.55 s`): Puppy shakes fluff off with a happy tongue-out grin and wagging tail (zero frown, zero injury, zero splat, zero angry character).
    3. `CURL_UP_NAP`: Occupies `1` HUD Nap Pillow (`napPillowsUsed += 1`). If `napPillowsUsed < maxNapPillows`, the puppy curls up cozily in the meadow background (or scampers playfully down the garden path) and play continues smoothly. When `napPillowsUsed == maxNapPillows`, phase transitions cleanly to `NAPTIME_OVER` (`"NAPTIME! GREAT BOUNCING!"`).
    - Bonus mercy mechanic in `ARCADE 16-BIT`: Clearing an entire wave with `0` cushion naps earns a `"WIDE AWAKE!"` bonus (`+250` pts) and fluffs `1` used Nap Pillow back open (`napPillowsUsed = max(0, napPillowsUsed - 1)`).

### 3.3 15-Wave Campaign (`StageCatalog.kt`) & `WaveFairnessTest` Contract
- **5 Chapters x 3 Waves (`ARCADE 16-BIT`):**

| Chapter | Setting & Backdrop | Breeds Introduced | Wave Targets (Pups + Rallies) | New Twist |
|---|---|---|---|---|
| **1** | **Sunny Treehouse Yard** (`bg_treehouse_yard.png`) | Biscuit, Fluffy | 6, 8, 10 pups + 1-hit Confetti Balloon | Gentle 1-pup-at-a-time onboarding -> overlapping 2-pup rhythm |
| **2** | **Bakery Balcony** (`bg_bakery_balcony.png`) | + Zoomie Corgi | 9, 11, 13 pups + 1-hit Confetti Balloon | Golden Squeaky Bone pickups (`1.35x` wide marshmallow) |
| **3** | **Boardwalk Pier** (`bg_boardwalk_pier.png`) | + Sleepy Pug | 11, 13, 15 pups + 2-volley Confetti Rally | Brisk Corgi + floaty Samoyed speed-contrast overlaps |
| **4** | **Starlight Barn** (`bg_starlight_barn.png`) | All 4 breeds | 13, 15, 17 pups + 2-volley Confetti Rally | Fireflies + dual-window launches from top & middle loft |
| **5** | **Cloudtop Carnival** (`bg_cloudtop_carnival.png`) | All 4 breeds | 15, 18, 20 pups + 3-volley Confetti Rally | Grand finale parade + rapid multi-arc juggling |

- **Fairness Proof (`WaveScheduler.kt` + `WaveFairnessTest.kt`):**
  - Before scheduling any puppy launch `(windowTier, breed, spawnTime)`, `WaveScheduler` computes the exact landing timestamps at Columns 1, 2, and 3 (`tCol1`, `tCol2`, `tCol3`) and verifies that `abs(tCol_k - existingImpact_j) >= MIN_CROSS_COL_GAP` (`0.52 s` Arcade / `0.38 s` Classic) whenever `k != existingCol_j`, and `>= 0.72 s` within the same column.
  - `WaveFairnessTest.kt` simulates all 15 campaign waves + 500 seconds of `CLASSIC 1984` and `ENDLESS` to assert zero impossible overlapping catches.

### 3.4 Canonical `GamePhase` State Machine & Persistence (`BounceSaveCodec.kt`)

```text
INTRO ---> READY ---> STAGE_SELECT ---> PLAYING <---> PAUSED
                                           |             |
                                           v             v
                                     STAGE_CLEAR    (RESTART / MENU)
                                           |
                                           v
                                     NAPTIME_OVER
```

- **Auto-Pause & Lifecycle Safety:** `onPause()` or Android `BACK` transitions `PLAYING -> PAUSED` cleanly and pauses music + active SFX.
- **Corruption-Safe Persistence (`BounceSaveCodec.kt`):** Atomic local serialization of high scores per ruleset (`ARCADE 16-BIT`, `CLASSIC 1984`, `ENDLESS`), highest unlocked chapter/wave (`1..15`), total puppies bounced, Settings toggles (`musicEnabled`, `sfxEnabled`, `hapticsEnabled`, `controlScheme`, `reducedMotion`), and safe fallback defaults on missing or corrupt strings.

---

## 4. 16-Bit Art Direction, Original Asset Manifest & Synthesized Audio Pipeline

Follow `/Users/guy/dev/android/games/common_ui/ASSET_PIPELINE.md` strictly so every visual and audio asset is 100% original, cohesive, license-safe, and verified before integration.

### 4.1 Visual Asset Direction & Processing (`scripts/process_sprites.py`)
- **Unified Style Prefix (`image-generator` subagents):**
  > `1990s 16-bit SNES cartoon arcade pixel art, crisp dark outlines, warm sunlit storybook colors, bouncy charming silhouettes, strictly NO text, NO letters, NO numbers, NO watermarks, NO UI chrome.`
- **Chroma-Key Rules:** All sprites generated `1:1` on flat solid `#FF00FF` magenta with generous margins, zero floor shadow, canonical `facing RIGHT` orientation (or front/side as noted), and **strictly NO pink, rose, or magenta colors anywhere on characters, collars, balloons, flowers, or marshmallow** (use cream/ivory `#FFF8EC` marshmallow with sky-blue trim `#38BDF8`, orange/teal/gold collars, dandelion yellow `#FACC15` and sky-lavender `#818CF8` flowers, and red/gold/cyan confetti).
- **Post-Processing & QA:**
  - `scripts/process_sprites.py` runs via `uv run --no-project --with pillow --with numpy` for corner-seeded 4-neighbor BFS alpha-cut, enclosed interior cutout pass (critical for wagon rails, marshmallow handle gaps, and puppy legs), 2px magenta edge despill, tight-crop + resize, and dark checkerboard (`#1C1412` / `#2C201C`) contact-sheet QA.

### 4.2 Complete Original Visual Asset Manifest (`app/src/main/assets/`)
- **5 Widescreen Backdrops (`sprites/bg_*.png`, `1024 x 576`, `0.72x` brightness + edge vignette, cover-aspect scaled across ultra-wide phones):**
  1. `bg_treehouse_yard.png` (Chapter 1 sunny green meadow & blue sky, clear center sky/floor for arcs)
  2. `bg_bakery_balcony.png` (Chapter 2 cobblestone village bakery square with warm bunting)
  3. `bg_boardwalk_pier.png` (Chapter 3 sunny coastal wooden pier & sparkling ocean horizon)
  4. `bg_starlight_barn.png` (Chapter 4 cozy twilight farmyard with warm lanterns & firefly sky)
  5. `bg_cloudtop_carnival.png` (Chapter 5 cheerful pastel sky carnival with distant hot-air balloons)
- **36 Alpha-Cut 16-Bit Sprites (`sprites/`):**
  - **Rescuers & Marshmallow Cushion (6):** `rescuer_barnaby_idle.png`, `rescuer_barnaby_bounce.png`, `rescuer_pip_idle.png`, `rescuer_pip_bounce.png` (`64px` h), `marshmallow_normal.png`, `marshmallow_squish.png` (`38px` h)
  - **Launch & Goal Characters (7):** `treehouse_wall.png` (`240px` h, left multi-window timber facade), `rascal_toss.png`, `rascal_giggle.png` (`54px` h), `rescue_wagon.png` (`110px` h, cozy quilted rescue wagon on right), `mama_biscuit_catch.png`, `mama_biscuit_cheer.png`, `mama_biscuit_bat.png` (`64px` h)
  - **4 Original Puppy Breeds x 3 Poses (12):**
    - `pup_biscuit_fly.png`, `pup_biscuit_happy.png`, `pup_biscuit_nap.png` (`38px` h)
    - `pup_fluffy_fly.png`, `pup_fluffy_happy.png`, `pup_fluffy_nap.png` (`40px` h)
    - `pup_corgi_fly.png`, `pup_corgi_happy.png`, `pup_corgi_nap.png` (`38px` h)
    - `pup_pug_fly.png`, `pup_pug_happy.png`, `pup_pug_nap.png` (`36px` h)
  - **Props, Flower Cushions & FX (11):** `flower_cushion_idle.png`, `flower_cushion_boing.png` (`44px` h), `confetti_balloon_1.png`, `confetti_balloon_2.png` (`42px` h), `pickup_squeaky_bone.png` (`32px` h), `fx_dandelion_puff.png` (`30px` h), `fx_heart_sparkle.png` (`24px` h), `fx_confetti_burst.png` (`36px` h), `fx_zzz_bubble.png` (`26px` h), `hud_nap_pillow_open.png`, `hud_nap_pillow_snooze.png` (`28px` h)
- **Branding, Fonts & System Splash:**
  - `fonts/arcade_ui.fnt` + `fonts/arcade_ui.png` (tabular monospace digits + crisp HUD/modal glyph set)
  - `images/happy_puppy_logo.png` (copied from `/Users/guy/dev/android/common/puppy_logo_w_word.png`)
  - `res/drawable-xxxhdpi/splash_branding_happy_puppy.webp` (`800x320`) + `values/styles.xml` `#0B1020` Android 12+ system splash + adaptive vector puppy-on-marshmallow launcher icon (`res/mipmap-anydpi-v26/`).

### 4.3 Original Synthesized 16-Bit Music & Sound Effects (`scripts/generate_audio.py`)
Synthesize all audio as original `22050 Hz` 16-bit mono PCM `.wav` files (zero third-party recordings, instant `SoundPool` decode, loudness-verified via `ffmpeg -af volumedetect`):
- **5 Original 16-Bit Music Tracks (`-6.0 dB` peak, SNES SPC700-inspired FM brass, pizzicato strings, glockenspiel & bouncy bass):**
  1. `music/title_meadow.wav` - Bright cheerful 16-bit storybook title theme
  2. `music/tarantella_bounce.wav` - Original 6/8 Italian folk-inspired bouncy tarantella (capturing the joyful upbeat spirit of the Public Domain *Tarantella Napoletana* / *Funiculi, Funicula* tradition)
  3. `music/rally_rush.wav` - Up-tempo celebratory variation during Confetti Balloon rallies & late waves
  4. `music/stage_clear_fanfare.wav` - Crisp celebratory trumpet + xylophone clear jingle
  5. `music/naptime_lullaby.wav` - Gentle music-box & celesta lullaby for `NAPTIME_OVER`
- **20 Original 16-Bit Arcade Sound Effects (`-0.7 dB` peak, cooldown-throttled `>= 45 ms`):**
  - *Bouncing & Arcs (5):* `boing_arc_1.wav` (C5 elastic twang), `boing_arc_2.wav` (E5), `boing_arc_3.wav` (G5 ascending pitch reward), `marshmallow_wide_boing.wav`, `pup_window_hop.wav`
  - *Rescue & Combos (5):* `pup_happy_yip.wav`, `wagon_snuggle_chime.wav`, `mama_cheer_chord.wav`, `combo_up_sparkle.wav`, `stage_clear_bark.wav`
  - *Cute Cushion Miss & Naptime (4):* `flower_cushion_poof.wav` (soft pillowy thump + chime), `pup_giggle_squeak.wav`, `pup_scamper_paws.wav`, `cozy_yawn_zzz.wav`
  - *Confetti Balloon & Pickups (4):* `balloon_toss_whoosh.wav`, `balloon_volley_bonk.wav`, `confetti_pop_cheer.wav`, `squeaky_bone_pickup.wav`
  - *UI & Controls (2):* `lane_snap_tick.wav`, `ui_tap_pop.wav`

---

## 5. Mobile Touch Controls, Option A Dark-First UI & Accessibility

### 5.1 Multi-Touch & Selectable Control Presets (`BounceInputController.kt`)
- **3 Selectable Control Presets (all targets `>= 48 u`, `>= 8 u` gaps, inset clear of gesture bars):**
  1. **`3-LANE TAP` (Default):** Three wide tap zones across the bottom rail (`x = 0..320`, `320..640`, `640..960`, `y = 0..84`) snap the marshmallow instantly to Column 1, 2, or 3 with zero travel lag (mirroring *Bouncing Babies*' direct `1/2/3` precision).
  2. **`DIRECT DRAG`:** Dragging anywhere in the lower deck slides the marshmallow 1:1 horizontally across `300..700` with subtle column-notch snap and zero slippery inertia.
  3. **`LEFT / RIGHT BUTTONS`:** Dedicated `>= 72 x 64 u` left-edge and right-edge step buttons (`pointerId`-isolated) for players who prefer classic two-thumb tapping.
- **Hardware Keyboard & Gamepad Bindings:** `1`/`2`/`3` keys snap directly to Columns 1/2/3; `Left`/`Right` or `A`/`D` step columns; `P`/`Esc`/Android `BACK` pause cleanly.

### 5.2 Option A Dark-First HUD & Modals (`BounceHudAndModals.kt`)
Follow `/Users/guy/dev/android/games/common_ui/STANDARDS.md`:
- **Shared Palette Tokens:** `bg_canvas = #0B1020`, `surface_hud = #11182C` (95% alpha), `surface_card_elevated = #18223D`, `border_subtle = #2B3A5C`, `scrim_modal = #070B16` (72% alpha), `text_primary = #F8FAFC`, `text_secondary = #94A3B8`, `accent_primary = #22D3EE`, `accent_warn = #F59E0B`, `accent_success = #34D399`.
- **Automated WCAG Contrast Verification:** `ThemeContrastTest.kt` asserts `>= 4.5:1` contrast for all text/background pairs and `>= 3.0:1` for UI accents.
- **Top HUD Bar (`52 u` tall, `y = 488..540`, inset clear of cutouts):**
  - Left: **Nap Pillows** row (`hud_nap_pillow_open` / `hud_nap_pillow_snooze` icons, `5` Arcade / `3` Classic) + Chapter/Wave pill (`C1-W2`).
  - Center: Rescued puppies progress bar (`6 / 10 PUPS`) + active `WIDE MARSHMALLOW` timer chip + `xCombo` badge.
  - Right: Tabular monospace `SCORE` + `>= 48 u` `PAUSE` button.
- **Screens & Modals:**
  - **Title (`READY`):** Ruleset selector (`ARCADE 16-BIT` / `CLASSIC 1984` / `ENDLESS`), **`PLAY`**, **`CHAPTER SELECT (15 WAVES)`**, **`HOW TO PLAY`**, **`SETTINGS`**, and **`ABOUT`**.
  - **Stage Clear (`STAGE_CLEAR`):** Puppies rescued, `"WIDE AWAKE!"` cushion-fluff bonus when zero naps occurred, score breakdown, and **`NEXT WAVE`**.
  - **Cozy Naptime (`NAPTIME_OVER`):** Wholesome summary showing all snoozing puppies curled up on flower cushions with `Zzz` bubbles, final score, `"NEW BEST!"` badge when beaten, **`PLAY AGAIN`**, and **`MAIN MENU`**.
  - **Settings (Option A Grouped Cards - Every Toggle Wired):**
    1. **Audio & Feedback:** Music (`On/Off`), Sound Effects (`On/Off`), Haptics (`On/Off`).
    2. **Controls:** Control Preset (`3-Lane Tap` / `Direct Drag` / `Left-Right Buttons`).
    3. **Accessibility:** Reduced Motion (`Off/On`, OR'd with system `ANIMATOR_DURATION_SCALE == 0`).
    4. **Data & About:** Reset Progress (confirmation dialog with **`Cancel`** safe default) and **About Puppy Bounce** (`versionName (versionCode)`, Happy Puppy badge, `"Offline-first - No data collected"`, Privacy Policy link, MIT License).
  - **Splash & Studio Intro (`StartupSplashController.kt`):** Android 12+ system splash (`#0B1020`, puppy emblem, `splash_branding_happy_puppy.webp`), handing over seamlessly into the `~1.1 s` tap-to-skip Happy Puppy Presents + game emblem intro.

---

## 6. Kotlin + libGDX Architecture & Exact File Layout

```text
/Users/guy/dev/android/games/puppy-bounce/
├── AGENTS.md
├── CLAUDE.md -> AGENTS.md
├── LICENSE                                  # MIT License (Copyright (c) 2026 guyguy2)
├── README.md
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/
│   ├── libs.versions.toml
│   └── gradle-daemon-jvm.properties         # Toolchain pinned to JDK 21
├── screenshots/                             # Verified Pixel_10 emulator captures
├── scripts/
│   ├── process_sprites.py                   # Alpha-cut, interior cutout, 2px despill, contact sheet
│   └── generate_audio.py                    # 5 original 16-bit music tracks + 20 SFX WAVs
└── app/
    ├── build.gradle.kts                     # libGDX 1.14.2, targetSdk = 36, copyAndroidNatives, R8
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml          # sensorLandscape, exported launcher, zero INTERNET perm
        │   ├── assets/
        │   │   ├── fonts/                   # arcade_ui.fnt + arcade_ui.png
        │   │   ├── images/                  # happy_puppy_logo.png
        │   │   ├── music/                   # 5 synthesized 16-bit WAV tracks (-6.0 dB peak)
        │   │   ├── sfx/                     # 20 normalized 16-bit SFX WAVs (-0.7 dB peak)
        │   │   └── sprites/                 # 5 chapter backdrops + 36 alpha-cut sprites
        │   ├── res/                         # Adaptive launcher icon + #0B1020 splash theme + strings.xml
        │   └── java/com/happypuppy/puppybounce/
        │       ├── AndroidLauncher.kt       # Splash hold, edge-to-edge dark bars, ANIMATOR_DURATION_SCALE
        │       ├── PuppyBounceGdxGame.kt    # Thin ApplicationAdapter, ExtendViewport(960, 540), lifecycle
        │       ├── sim/                     # 100% PURE KOTLIN (zero android.* / com.badlogic.gdx.* imports)
        │       │   ├── BounceModels.kt      # Ruleset, PuppyBreed, ActiveFlyer, CushionEvent, GamePhase
        │       │   ├── StageCatalog.kt      # 5 chapters x 3 waves (15 stages) + Classic 1984 + Endless
        │       │   ├── ArcPhysics.kt        # Exact parabolic hop solver, column catch box, wide-bone buff
        │       │   ├── WaveScheduler.kt     # Deterministic wave stream with cross-column impact fairness
        │       │   ├── BounceEngine.kt      # 60 Hz fixed-step accumulator, scoring, rallies, nap outcomes
        │       │   └── BounceSaveCodec.kt   # Corruption-safe high scores, unlocked stages & settings codec
        │       ├── render/
        │       │   ├── BounceSprites.kt     # Texture loader & centralized dispose()
        │       │   ├── MeadowBackdropRenderer.kt # Cover-aspect chapter backdrops + floating clouds/fireflies
        │       │   └── BounceWorldRenderer.kt # Painter's order, marshmallow squash, cushion naps, GL_BLEND
        │       ├── input/
        │       │   └── BounceInputController.kt # Pointer-isolated 3-Lane Tap / Direct Drag / L-R Buttons + keys
        │       ├── audio/
        │       │   └── BounceAudioController.kt # Cooldown SFX pool, ascending bounce pitch, music, haptics
        │       ├── ui/
        │       │   ├── GameUiPrimitives.kt  # Option A dark-first HUD bar, modal cards, buttons, hit-testing
        │       │   ├── StartupSplashController.kt # Tap-to-skip Happy Puppy intro controller
        │       │   └── BounceHudAndModals.kt # Top HUD, Title, Chapter Grid, Stage Clear, Naptime, Settings, About
        │       └── data/
        │           └── GameRepository.kt    # Local Preferences (rulesets, unlocked waves, audio/controls)
        └── test/java/com/happypuppy/puppybounce/sim/
            ├── WaveFairnessTest.kt          # Proves >= 0.52s Arcade / >= 0.38s Classic landing separation
            ├── ArcPhysicsTest.kt            # Exact parabolic trajectory arrival at Columns 1, 2, 3 & Wagon
            ├── PuppyRescueAndNapTest.kt     # 3-bounce rescue, scoring, combos, cute cushion nap, zero harm
            ├── ConfettiRallyTest.kt         # Confetti Balloon counter-volleys & harmless cushion pop retry
            ├── SaveCodecTest.kt             # Round-trip high scores, unlocked waves, settings, corrupt fallback
            └── ThemeContrastTest.kt         # WCAG >= 4.5:1 text & >= 3.0:1 UI accent contrast assertions
```

---

## 7. Phased Implementation & Verification Plan

### Phase 1: Repository Scaffold, Pure-Kotlin Simulation & Fairness Proofs
1. Scaffold `/Users/guy/dev/android/games/puppy-bounce/` (`com.happypuppy.puppybounce`, Gradle `9.9.2`, AGP `9.5.2`, libGDX `1.14.2`, `targetSdk = 36`, `copyAndroidNatives`, `useLegacyPackaging = false`, R8 + `proguard-rules.pro`, `gradle-daemon-jvm.properties` JDK 21, zero `INTERNET` permission, `AGENTS.md`, `CLAUDE.md -> AGENTS.md`, MIT `LICENSE`, synced shared skills).
2. Implement all `sim/` modules (`BounceModels.kt`, `StageCatalog.kt`, `ArcPhysics.kt`, `WaveScheduler.kt`, `BounceEngine.kt`, `BounceSaveCodec.kt`) with zero Android or libGDX imports.
3. Write `>= 45` deterministic JVM unit tests covering parabolic arc landing accuracy, `WaveFairnessTest` across all 15 campaign waves + Classic/Endless, cute non-destructive flower-cushion nap outcomes (verifying zero lethal/harm flags and proper `NAPTIME_OVER` transition), Confetti Balloon rallies, Golden Squeaky Bone buffs, save codec round-trips, and WCAG contrast tests.

### Phase 2: Custom 16-Bit Art, Contact-Sheet QA & Synthesized Audio
1. Launch parallel `image-generator` subagents using the unified 16-bit SNES cartoon pixel-art style prefix to generate all `5` widescreen chapter backdrops and `36` sprites on flat `#FF00FF` magenta (zero pink/magenta on subjects).
2. Run `scripts/process_sprites.py` via `uv` for BFS alpha-cut, enclosed interior cutout pass, 2px magenta despill, tight-crop/resize, and dark checkerboard contact-sheet QA; visually inspect and regenerate any asset with uncut pockets or fringe halos.
3. Copy `/Users/guy/dev/android/common/puppy_logo_w_word.png` to `assets/images/happy_puppy_logo.png` and wire `arcade_ui.fnt/.png`, `#0B1020` system splash, and adaptive vector launcher icon.
4. Run `scripts/generate_audio.py` to synthesize all `5` original 16-bit music tracks (`-6.0 dB` peak) and `20` original 16-bit SFX (`-0.7 dB` peak), and verify every `.wav` file with `ffmpeg -af volumedetect`.

### Phase 3: Rendering, Selectable Touch Controls, Audio & Option A UI
1. Implement `BounceSprites.kt`, `MeadowBackdropRenderer.kt`, and `BounceWorldRenderer.kt` (strict painter's order, cover-aspect backdrops, marshmallow bounce squash-and-stretch, ground cushion target rings, adorable dandelion-puff cushion misses with snoozing puppies and `Zzz` bubbles, confetti bursts, `GL_BLEND` hygiene, zero per-frame allocations).
2. Implement `BounceInputController.kt` (`3-LANE TAP`, `DIRECT DRAG`, `LEFT / RIGHT BUTTONS`, hardware keyboard) and `BounceAudioController.kt` (cooldown SFX pool, ascending bounce notes, clean lifecycle stop, haptics, `reducedMotion`).
3. Implement `GameUiPrimitives.kt`, `StartupSplashController.kt`, `BounceHudAndModals.kt`, `GameRepository.kt`, `PuppyBounceGdxGame.kt`, and `AndroidLauncher.kt`.

### Phase 4: Full Verification Gate, `Pixel_10` Smoke Test & Local Commit
1. Run full Gradle verification:
   ```bash
   JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
     ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
   ```
2. Verify `16 KB` ELF page alignment (`align 2**14` or `2**16`) on all `lib/arm64-v8a/*.so` and `x86_64` entries inside `app-release.apk` via `llvm-objdump -p`.
3. Install and smoke-test `app-release.apk` on `Pixel_10` (`-s emulator-5564`) exercising `ARCADE 16-BIT`, `CLASSIC 1984`, `ENDLESS`, all 3 touch control presets, Confetti Balloon rallies, Golden Squeaky Bone pickups, cute flower-cushion misses & `NAPTIME_OVER`, Pause/Resume + `HOME` auto-pause, Settings, and About with clean `logcat` and verified screenshots in `screenshots/`.
4. Write `README.md` with screenshot gallery, *Bouncing Babies* (1984) & *Earthworm Jim 2: Puppy Love* heritage, architecture tree, and `[MIT](LICENSE)` link, then initialize local git and commit verified changes cleanly on `main` (never push to remote or publish to Google Play without explicit approval).
