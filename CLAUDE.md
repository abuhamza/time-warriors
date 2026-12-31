# CLAUDE.md

TimewGUI is a desktop GUI for the [Timewarrior](https://timewarrior.net/) CLI (`timew`), in Kotlin and Compose Multiplatform for macOS, Linux and Windows. The sidebar says "TimeTrackAI" on purpose.

- `PRODUCT.md`: users, principles, constraints and terminology. Read it before adding or changing a feature.
- `DESIGN.md`: the design system. Read it before changing how something looks or adding a component.
- `.agents/rules/`: read `ui.md` before changing UI code and `tests.md` before changing tests, unless your tool has already loaded them.
- `.github/RELEASING.md`: read it when a release, the release PR or the cask PR is stuck.

## Commands

`make help` lists all targets. `make build` compiles and runs the unit tests, as CI does. Also run `make integration-test` after changing `TimewCli.kt`: it tests against the installed `timew`, on a temporary database.

**The app and `timew` work on the user's real time records.** For anything you run yourself, set `TIMEWARRIORDB` to a throwaway directory that contains an empty `timewarrior.cfg`. On Linux the `run-timewgui` skill does this for you, and isolates settings and tasks too.

## Working with timew

1. All access goes through `TimewCli.kt`, never through Timewarrior's data files or a `timew` process started elsewhere.
2. `timew` renumbers intervals whenever one is added or removed, so a stored interval ID may belong to another interval. Wrap commands in `TimewCli.onInterval(interval) { id -> ... }`, which looks up the current ID under the lock.
3. `timew` reads words such as `week`, `5min` or `@2` as dates or options and has no escape for them. Commands that store user text as tags or annotations go through `executeStoring`, which refuses such words.
4. After changing intervals call `TimelineViewModel.refreshIntervals()`, after starting or stopping the timer `TimerViewModel.refreshActiveState()`. `Main.kt` and the screens reload the rest when these two change.
5. `TimewCli` returns `Result`, and the user must learn of every failed action. View models report it through `onError`, and failed background loading through `onLoadError`. If a form shows the reason itself, don't report it a second time.

## Texts and languages

- Every text people see is in `domain/text/Texts.kt`, and in all five languages in the same pull request. The compiler finds a missing one. `PRODUCT.md` has the word list.
- A text is a whole sentence, with values as parameters. Never join parts: the word order differs.
- Composables read `LocalTexts.current`. Messages made elsewhere are a `Phrase { it.errors.… }`, which gets its language when it is shown.
- Names of months and weekdays come from the language files, never from Java: the packaged app has only English ones.
- The MCP server always speaks English.

## AI access

`TimewGUI --mcp` runs an MCP server (`mcp/`) instead of the window, often while the app is open on the same data.

- With `--mcp` only protocol messages go to stdout, everything else to stderr.
- The server must not load `AppState`, view models or Compose. `scripts/smoke-mcp.py` checks this on a packaged app, at startup and for a refused call.
- Every change of tasks goes through `TaskRepository.change`, or its `delete` and `restore`. They lock and reread the file, which both programs write.
- Look up and change an interval within one `TimewCli.exclusively` or `onInterval`, which also lock out the other program.

## Figures

- Days count in whole minutes, and intervals are split at midnight (`IntervalTotals.kt`), so that shown figures add up.
- Overtime and reports share one rule: today's missing hours count only once the day is over (`Overtime.kt`, `Report.kt`).

## Platform facts

- Idle detection on Linux needs X11 with `libXss`, or GNOME. Elsewhere `getIdleSeconds()` returns null, which means unknown, not 0.
- Launch at login only works in a packaged app (`jpackage.app-path` is set). The system's own entry is the only record of the setting.
- Settings are in `java.util.prefs.Preferences`, tasks in `~/.config/timewgui/tasks.json`.
- Use `kotlin.time.Instant`; `kotlinx.datetime.Instant` no longer exists.

## Pull requests and releases

- PRs are squash-merged and **the PR title becomes the changelog entry**. It must be a Conventional Commit: `fix:`, `perf:` and `revert:` give a patch release, `feat:` a minor one, `!` after any type a major one. Other types release nothing.
- release-please keeps a PR titled `chore(main): release X.Y.Z` open. Merging it publishes to all users, so merge it only when the user asks for a release. "Merge the PR" means the feature PR.
- The release sets `appVersion`, `CHANGELOG.md`, `Casks/timewgui.rb` and the tag. Leave all four to it.
