# Puppy Bounce - AGENTS.md

Repo-specific contract for **Puppy Bounce**. Workspace rules in [../AGENTS.md](../AGENTS.md) also apply.

## Identity
- **Package ID:** `com.happypuppy.puppybounce`
- **Stack:** libGDX `1.14.2` (Kotlin, JVM `17`); `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`; `sensorLandscape` (`ExtendViewport(960f, 540f)`, Y-up); zero `INTERNET` permission.

## Architecture & Invariants
- `sim/`, `ui/BounceTheme.kt`, and `ui/StartupSplashController.kt` MUST have zero `android.*` or `com.badlogic.gdx.*` imports so JVM unit tests execute deterministically.
- `render/`, `input/`, `audio/`, `ui/`, and `data/` (`GameRepository`) preserve zero-GC `render()` loops, cover-aspect backdrops, `GL_BLEND` restoration after `SpriteBatch.end()`, and full resource disposal in `dispose()`.
- Preserve the cute, non-destructive failure outcome invariant: missed puppies boing softly onto dandelion flower cushions (`BOING_CUSHION` -> `GIGGLE_SHAKE` -> `CURL_UP_NAP`), giggle unharmed, and curl up on HUD Nap Pillows until `NAPTIME_OVER` (zero harm, splat, death, ghosts, or violence).
- Preserve all three rulesets (`ARCADE_16BIT` 15-wave campaign, `CLASSIC_1984`, `ENDLESS_MEADOW`), all 3 selectable control presets (`THREE_LANE_TAP`, `DIRECT_DRAG`, `LEFT_RIGHT_BUTTONS`), and deterministic `WaveScheduler` fairness separation.

## Build & Verify
- Gradle Java Home: `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"`
- Emulator target: `Pixel_10` via `-s emulator-5564` (never bare `adb`, never physical devices).
- Verification gate: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease` + 16 KB ELF alignment check via `llvm-objdump -p`.

## Agent Execution

- Use subagents (`invoke_subagent`, `run_workflow`, `/swarm`) and/or Rex panes running separate `agy` instances (`rex split` / `rex window new ... -- agy -i "..."` or `agy -p "..."`) as needed when parallelism, context isolation, or a live monitorable session makes sense. Skip delegation for trivial edits; isolate concurrent writers via `workspace: "share"` or `git worktree add`, and follow `/Users/guy/dev/android/AGENTS.md` (Section 4) and `android-orchestration`.
- Prompt the user **one decision or action at a time** (multiple choice via `ask_question` when available, with `(Recommended)` first and a brief reason; see `/Users/guy/dev/android/AGENTS.md` Section 5).
- **UI Controls:** Prefer clear, recognizable icons over text labels in buttons, toolbars, and compact controls whenever the meaning is obvious (pair icon-only controls with localized `contentDescription`, tooltips where helpful, and `>= 48.dp` touch targets; keep concise text only when an icon alone would be ambiguous).
