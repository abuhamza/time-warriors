# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

TimewGUI is a desktop app, not a website. `web` is the closest value the schema allows. The UI is Kotlin and Compose Multiplatform for Desktop: there is no HTML, CSS or browser, and the iOS and Android guidance does not apply.

## Users

**Primary:** an employee, typically a developer, who already uses Timewarrior and has set working hours. They track work against a daily or weekly target, need an overtime balance they can trust, and need reports they can hand in.

**Secondary:** Timewarrior CLI users who want to see and correct their data visually, whether or not they track overtime.

## Product Purpose

Timewarrior (`timew`) is a capable command-line time tracker with no GUI of its own. TimewGUI lets people track, review, correct and report their time without memorizing command syntax, while their data stays fully usable from the terminal.

It succeeds when the user can start tracking within seconds, sees at a glance how today and the overall balance stand, and can fix a wrong or missing entry without opening a terminal.

## Positioning

A local desktop app that combines three things:

1. **Your `timew` data, visible.** Every interval change is a `timew` command, so the GUI and the terminal stay interchangeable. No account, no cloud service.
2. **An honest overtime balance.** It accounts for target hours, chosen workdays, excluded dates and approved absences, and points out workdays with no tracked time instead of silently counting them.
3. **Tasks and time together.** A local task board is tied to the timer, so planned work and tracked time live in one place.

## Operating Context

- Runs next to the user's work all day. The timer is visible in the top bar and in the system tray.
- Used alongside the terminal: intervals may change outside the app at any time.
- Typical moments: plan the day, start or switch work, fill a gap or correct an entry, check the balance, export a report for a week or month.
- With AI access on, the user's own AI app works on the same entries and tasks, whether TimewGUI is open or closed. So tasks, too, may change outside the app. What the AI reads goes to its provider.
- absence.io is the one external service TimewGUI connects to, and it is optional. Approved absences sync from it and are excluded from the overtime calculation.

## Capabilities and Constraints

**Screens:** Dashboard, Timeline (day and week), Reports, Tags, Tasks, Settings.

**Confirmed functionality** (as of `origin/main`, 2026-12-30):

- Start, stop, continue and cancel the timer, with tags and an optional start time.
- Edit, move, split, join, retag, annotate and delete intervals, also by dragging on the day timeline; fill an untracked gap from the home screen or the timeline.
- Reports for current and previous periods, with time by tag and PDF export to a folder of the user's choice, by default `TimewGUI/Exports` in their home folder.
- Daily and cumulative overtime balance, decimal target hours, excluded date ranges.
- Local task board with recurring tasks, linked to intervals through generated tags. One-off tasks can have a due date, and dragging puts tasks in order.
- Today's tasks on the home screen: those planned for today, due, repeating today or running, with a field to add one. Tasks left from an earlier day are offered again. A task joins today when its timer starts, wherever that happens.
- Three themes, Tide (default), African Savanna and Granite, each light, dark or following the system.
- Idle detection on macOS, Windows, and Linux with X11 or GNOME. Launch at login for the installed app on all three systems.
- AI access, off by default: the user's own AI app can look at, add, change and delete time entries and tasks, and plan tasks for a day, through an MCP server in the installed app. Settings has the switch and the setup text for the main AI apps, and JSON for others.

**Constraints:**

- All Timewarrior access goes through the `timew` CLI. The app never reads or writes Timewarrior's data files.
- `timew` must be installed. Its absence is a real first-run state that the UI has to handle.
- CLI calls can fail or take time, so every action needs a visible failure state.
- App settings and tasks are stored locally, separate from Timewarrior's own configuration.

**Known gaps:**

- Undo in the UI is described in the PRD but not built.
- Idle detection can't work on Linux desktops with Wayland other than GNOME. Settings says so.

**Terminology:** use Timewarrior's words: interval, tag, annotation. App-specific terms: overtime balance, target hours, workday, excluded dates, unreviewed days, task. A task is *planned* for the day on whose list it is, and *due* on the day by which it must be done.

**Undecided:** AI inside the app. It was removed in December 2026 because it relied on a private backend, and is planned to return, using the user's own AI or a publicly available one. No design or date is set.

## Brand Commitments

- Product name: **TimewGUI**.
- Sidebar name: **TimeTrackAI**. The difference is intentional and must be kept.
- **Tide** is the default look; **African Savanna** and **Granite** are choices in Settings. Granite is the neutral one, with stronger text contrast and colors that work with red-green color blindness. Themes bring only colors, tag colors and an optional banner on the home screen; layout, type and spacing are shared. `DESIGN.md` documents them.
- The savanna landscape follows the time of day. People can turn that off in Settings.

## Evidence on Hand

- Public repository and releases: https://github.com/abuhamza/time-warriors, with `.dmg`, `.deb` and `.msi` packages.
- App icon: `src/main/resources/icon.png`, `icon.icns`, `icon.ico`.
- Feature history: `CHANGELOG.md`. Original requirements: `PRD.md`, partly out of date.
- There are no testimonials, case studies, user research, usage numbers or press. Do not invent any.

## Product Principles

1. **The CLI stays the source of truth.** Never show or do something that would make the GUI and `timew` disagree.
2. **The balance must be trustworthy.** Show what it is based on, and surface missing or doubtful days.
3. **Fixing time is as important as tracking it.** Forgotten starts and gaps are normal; correcting them should be quick.
4. **Three platforms, one standard.** macOS, Linux and Windows matter equally. A feature limited to one platform must say so, not fail silently.
5. **Local by default.** No account. Any external service is optional and clearly the user's choice.
