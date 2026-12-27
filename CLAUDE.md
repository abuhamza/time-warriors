# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

TimewGUI is a Compose Multiplatform desktop GUI for the [Timewarrior](https://timewarrior.net/) CLI (`timew`). It provides visual time tracking while preserving full CLI data compatibility. The sidebar branding is "TimeTrackAI".

- **Kotlin 2.1.20** / **Compose Multiplatform 1.10.1** (Desktop) / **JDK 21**
- Root package: `com.timewgui`, entry point: `Main.kt`

## Build & Run Commands

The Makefile defaults `JAVA_HOME` to the macOS Homebrew path (`?=`), override with env var on Linux.

```bash
make run              # Run in foreground
make build            # Full build (compile + jar)
make compile          # Compile only (~12s incremental, ~1.5min full)
make clean            # Clean build artifacts
make package-dmg      # Package macOS .dmg
make package-deb      # Package Linux .deb
make integration-test # Tests against the real timew (needs timew installed)
```

Or directly: `./gradlew run`, `./gradlew build`, `./gradlew compileKotlin`

Tests live in `src/test/kotlin/` using JUnit 5, MockK, and kotlinx-coroutines-test. Run with `make test` or `./gradlew test`. Tests tagged `integration` run the real `timew` on a temporary database and only run with `make integration-test`.

## Releasing

Never push a tag or create a release by hand. release-please keeps a release PR open with the next version and the changelog; merging it builds, tests and publishes everything (`.github/workflows/release.yml`).

- PRs are squash-merged and **the PR title becomes the changelog entry**, so it must follow Conventional Commits: `fix:`, `perf:` and `revert:` give a patch release, `feat:` a minor one, and `!` after any type (as in `feat!:`) a major one. Other types do not trigger a release
- Each release thanks everyone who contributed to it, except the owner and bots, by @mention in the GitHub release notes; no need to credit people in PR titles
- Do not edit `appVersion`, `CHANGELOG.md` or `Casks/timewgui.rb` by hand: the release does that
- If a release fails halfway, fix the cause, then run Actions → Release → Run workflow with the tag (`vX.Y.Z`)
- If the tagged code itself is broken, no retry helps: delete the draft release, merge a fix, and ship the next version
- If the release PR or the cask PR keeps waiting for `CI` or `PR title`, click "Approve workflows to run" on that PR
- If a release shows up twice as a draft, delete the one without packages

## Dev Feedback Loop (UI Verification)

After UI-affecting changes, verify visually:

```bash
make dev-feedback     # Full cycle: stop → run-bg → wait-window → screenshot
```

Or step by step: `make run-bg` → `make wait-window` → `make screenshot` → read `screenshots/latest.png`

First-time macOS setup: grant Screen Recording permission to the calling app via System Settings → Privacy & Security → Screen Recording.

## Architecture

### MVVM with CLI-as-Backend

The GUI **never** reads/writes Timewarrior's `.data` files directly. All data flows through `timew` CLI commands:

```
AppState (owns TimewCli singleton, navigation, settings)
  ├── TimerViewModel(timewCli, onError)
  ├── TimelineViewModel(timewCli, onError)
  ├── ReportViewModel(timewCli)
  ├── TagViewModel(timewCli, onError)
  ├── IdleViewModel(timewCli, timerViewModel, appState, onError)
  ├── TaskViewModel(taskRepository, timewCli, onError)
  ├── LaunchAtLoginViewModel(onError)
  └── OvertimeViewModel(timewCli, appState, onError)
```

### Critical Rules

1. **All `timew` interactions go through `TimewCli.kt`** — never call `timew` directly from UI code
2. **All CLI methods return `Result<T>`** — always handle both `onSuccess` and `onFailure`
3. **After any mutation** (delete, modify, tag, etc.), call `refreshIntervals()` on `TimelineViewModel`
4. **`AppState` owns the `TimewCli` singleton** and passes it to ViewModels via constructor injection
5. **Never send a stored interval ID to `timew`** — it renumbers intervals whenever one is added or removed. Wrap the command in `TimewCli.onInterval(interval) { id -> ... }`, which looks up the current ID under the lock
6. ViewModels use `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`; CLI calls are `suspend` on `Dispatchers.IO`

### Source Layout

- `domain/` — CLI wrapper (`TimewCli.kt`), data models (`Interval.kt`, `Task.kt`), idle detection, launch-at-login, recurrence engine
- `domain/api/` — External integrations (absence.io client, Hawk auth)
- `domain/repository/` — Data persistence (`TaskRepository`)
- `domain/export/` — PDF report export (`PdfReportExporter.kt`)
- `viewmodel/` — `AppState` and one ViewModel per concern
- `ui/theme/` — themes (Tide, African Savanna), typography, dimensions
- `ui/components/` — reusable composables; `Controls.kt`, `Table.kt` and `TimewDialog.kt` before stock Material parts
- `ui/screens/` — Dashboard, Timeline, Reports, Tags, Tasks, Settings
- `ui/navigation/Screen.kt` — screen enum for routing

## Theme & Styling

The app has two themes, each light and dark: **Tide** (default) and **African Savanna**. The user picks one in Settings. `PRODUCT.md` says for whom the app is, `DESIGN.md` describes the design system.

- Use `LocalTimewColors.current` for custom tokens — do NOT use `MaterialTheme.colorScheme` for custom tokens, and no fixed colors in screens: they must work in every theme
- `accent` is a fill with `onAccent` on it; text in the accent color is `accentText`, on cards `accentOnCard`. `ThemeContrastTest` checks the pairs
- Times/durations **must** use `TimewTypography.monospace`
- Icons are in `TimewIcons.kt`. Don't add `material-icons-extended`: it takes up 36 MiB, and CI fails if the `.deb` is over 90 MiB
- Tag colors: 8 slots. The slot of a tag is stored, the theme decides its color (`TagViewModel`)
- Timeline blocks use 0px border radius (sharp corners) — intentional
- The Savanna banner is a Canvas drawing that follows the time of day, unless that is turned off in Settings. Tide has no banner

### Key Dimensions

| Constant | Value |
|---|---|
| `sidebarWidth` / collapsed | 200.dp / 56.dp |
| `borderRadiusCard` | 8.dp |
| `borderRadiusControl` | 6.dp |
| `controlHeight` | 36.dp |
| `bannerHeight` | 130.dp |

### Figures

- Days count in whole minutes, and intervals are split at midnight (`IntervalTotals.kt`), so that shown figures add up
- Overtime and reports share one rule: today's missing hours count only once the day is over (`Overtime.kt`, `Report.kt`)

## Known Gotchas

- `kotlinx.datetime.Instant` is deprecated — use `kotlin.time.Instant` for new code
- `Icons.Outlined.Label` is deprecated — use `Icons.AutoMirrored.Outlined.Label`
- First macOS launch after full rebuild may crash with MetalRedrawer error — just run again
- `timew` must be installed and on PATH
- `timew` reads words such as `week`, `5min` or `@2` as dates or options, never as tags or annotations, and has no escape. Commands that store user text go through `executeStoring` in `TimewCli.kt`, which refuses them
- Idle detection on Linux needs X11 with `libXss`, or GNOME. Elsewhere `getIdleSeconds()` returns null, which is not the same as 0
- Launch at Login only works from a packaged app (`jpackage.app-path` is set); the system entry is the only record of the setting
- Settings are persisted via `java.util.prefs.Preferences` (separate from `~/.timewarrior/timewarrior.cfg`)

## Design Preferences

- Information density is valued — avoid unnecessary whitespace or decorative elements
- Canvas-based rendering preferred for timeline visualizations
- Figures lead and can be traced to the intervals behind them; color marks only tags and state
