# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [1.5.1](https://github.com/abuhamza/time-warriors/compare/v1.5.0...v1.5.1) (2026-12-26)


### Bug Fixes

* refuse tags and annotations that Timewarrior would misread ([#32](https://github.com/abuhamza/time-warriors/issues/32)) ([9affc2e](https://github.com/abuhamza/time-warriors/commit/9affc2e2428e4a8fb12293fc0fbe889443906ab0))

## [1.5.0](https://github.com/abuhamza/time-warriors/compare/v1.4.0...v1.5.0) (2026-12-26)


### Features

* accept decimal target hours, such as 38.5 ([#12](https://github.com/abuhamza/time-warriors/issues/12)) ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* add last week, last month and last year as report ranges ([#9](https://github.com/abuhamza/time-warriors/issues/9)) ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* export reports to PDF, with a configurable target directory ([#11](https://github.com/abuhamza/time-warriors/issues/11)) ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* fill a gap by clicking untracked time on the timeline ([#10](https://github.com/abuhamza/time-warriors/issues/10)) ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* remove the AI features: the dashboard summary, "Plan Todo" task generation, and the AI Integration settings; the stored API URL and token are deleted on the next start ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* show start and end times in the report table ([#7](https://github.com/abuhamza/time-warriors/issues/7)) ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))


### Bug Fixes

* delete, split, save or continue the right interval when a timer was started meanwhile ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* install the .deb on systems without a desktop menu, such as WSL ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* keep edits to an interval's start, end and tags from overwriting each other ([#6](https://github.com/abuhamza/time-warriors/issues/6)) ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* make long reports scroll ([#8](https://github.com/abuhamza/time-warriors/issues/8)) ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* show errors reported by `timew` instead of treating them as success ([#6](https://github.com/abuhamza/time-warriors/issues/6)) ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))
* update the interval lists when a timer starts or stops ([ff3b15e](https://github.com/abuhamza/time-warriors/commit/ff3b15e5dc17d60f4e1f85e09c3d72576b6ffa83))

## [1.0.0] - 2026-03-01

### Added

- **Timer management** — start, stop, continue, and cancel time tracking intervals with real-time elapsed display
- **Tag system** — assign tags to intervals with 8 earth-tone color slots, archive/unarchive support, and per-tag interval browsing
- **Annotations** — add notes to intervals for context
- **Timeline views** — day and week modes with canvas-based hourly visualization, color-coded tag blocks, and daily totals
- **Date navigation** — previous/next day/week, jump to specific date, jump to today
- **Interval editing** — modify start/end times, move, split, join, retag, and annotate intervals via detail panel
- **Dashboard** — daily progress indicator, overtime balance card, top weekly tags, and canvas-drawn African Savanna banner
- **Reports screen** — today/week/month/year filters with interval table and time-by-tag bar chart
- **Tags screen** — two-pane layout with active/archived filter and tag-scoped interval browser
- **Tasks screen** — local task board with TODO/In Progress/Done/Archived statuses, timer integration, and time aggregation per task
- **Task persistence** — file-based storage at `~/.config/timewgui/tasks.json`
- **Settings screen** — configurable daily/weekly hour targets, theme selection, default context tags
- **Overtime tracking** — daily and cumulative balance calculation against configurable targets with workday filtering
- **Excluded date ranges** — manually exclude vacation/holiday periods from overtime calculations
- **absence.io integration** — sync approved absences via Hawk-authenticated API to auto-exclude from overtime
- **Idle detection** — macOS HID idle time polling with configurable threshold and pause/discard dialog
- **Launch at Login** — macOS Launch Agent creation for automatic startup
- **Dark/Light theme** — "African Savanna" warm earth-tone palette with system theme detection
- **Collapsible sidebar** — navigation with "TimeTrackAI" branding and expand/collapse toggle
- **Top bar timer** — persistent active timer display with quick start/stop controls
- **CLI-as-backend architecture** — all data flows through `timew` commands for full Timewarrior compatibility
- **Test suite** — 41 tests across 8 test files covering models, CLI wrapper, repository, and ViewModels
