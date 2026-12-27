---
name: run-timewgui
description: Build, start, run, drive, test and screenshot TimewGUI (TimeTrackAI, time-warriors) on Linux. Use when asked to run or start the app, take a screenshot of its UI, click through a screen, or check that a UI change works in the real app.
---

TimewGUI is a Compose Desktop app around the `timew` CLI. Drive it with
`.agents/skills/run-timewgui/driver.py`: it runs the app on a virtual display and clicks things by their name, which it
reads from the app's accessibility tree.

Each run has its own timew database, settings, home folder and D-Bus-free environment in `.dev/driver/`, so it never
touches the user's time tracking or an installed TimewGUI that is running. Every worktree has its own.

Paths are relative to the repo root.

## Prerequisites

Ubuntu 24.04:

```bash
sudo apt-get update
sudo apt-get install -y openjdk-21-jdk xvfb xdotool timewarrior python3 libxss1
```

`libxss1` is only for idle detection. `JAVA_HOME` is only needed if the JDK is not in `/usr/lib/jvm/java-21-openjdk-amd64`.

## Run (agent path)

`start` builds what has changed, replaces the running instance and returns once the window is there (about 3 s, or 20 s
after a clean checkout). Run it again after every code change.

```bash
d=.agents/skills/run-timewgui/driver.py
$d start --seed                  # two weeks of sample intervals
$d click "Start timer"
$d type "Café"
$d key Return                    # makes it a tag
$d click Start
$d wait "Stop timer"
$d timew export                  # what the app has really stored
$d shot running                  # prints the path; look at the picture
$d click Timeline
$d tree                          # everything on the screen
$d stop
```

Screenshots are in `.dev/driver/shots/`, the output of the app is in `.dev/driver/app.log`.

| Command | |
|---|---|
| `start` | `--seed`, `--dark`, `--theme savanna`, `--size 800x600`, `--pref KEY=VALUE` (keys: `PREF_*` in `AppState.kt`), `--keep` (data and settings of the last run; only `--size` and `--pref` still count) |
| `tree [FILTER]` | role, name, value, `[x, y, width, height]` and state of what is on the screen |
| `shot [NAME]` | screenshot |
| `click NAME` | exact name first, then part of a name. Waits up to 5 s for it and scrolls to it. `--role "push button"`, `--nth 1`, `--double`, or `--at X Y` |
| `drag X1 Y1 X2 Y2` | for blocks on the timeline, which are drawn on a canvas and so not in the tree |
| `type TEXT`, `key KEY...` | into what has the focus; `ctrl+a`, `Escape`, `Tab` |
| `scroll STEPS` | negative is up; `--at X Y` |
| `wait TEXT` | `--gone`, `--timeout SECONDS` |
| `timew ARGS...` | the real `timew` on the app's database |

Other states worth a look:

```bash
$d start --seed --dark --theme savanna --pref landscape_follows_clock=false
$d start --seed --size 800x600   # below 900 the sidebar is collapsed
```

## Test

Most changes to `domain/` and `viewmodel/` need no window. One class, then everything:

```bash
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
./gradlew test --tests '*OvertimeTest'
./gradlew test
./gradlew integrationTest        # with the real timew, on a temporary database
```

## Run (human path)

`make run` opens the window on the user's desktop, **with their real timew data**. Not for agents.

## Gotchas

- **`make dev-feedback`, `make wait-window` and `make screenshot` only work on macOS** (Quartz, `screencapture`). On
  Linux use the driver.
- **Idle detection is off here**, as nobody moves the mouse on a virtual display and the idle dialog would appear in the
  middle of a check. To test it: `start --pref idle_detection_enabled=true --pref idle_threshold_minutes=1`, then start a
  timer and `wait "Keep tracking" --timeout 140`. Its "Stop timer" is `--nth 1`; the one of the main window is 0.
- **Changes made with `driver.py timew` don't show up at once**: a started or stopped timer within 10 s, other intervals
  within a minute. `wait` with `--timeout 70`.
- **Rows further down a list are not in the tree** until they are scrolled into view, on Home, Reports, Tags and Tasks.
  `scroll 5`, then `click`. On the other pages `click` scrolls by itself.
- **`timew` takes words such as `later` or `week` for dates**, also here. Use tags like `focus`.
- **The page behind an open dialog stays in the tree.** What belongs to the dialog comes last.
- **`off-screen` in the tree** means that it is there, but scrolled away. It won't be in the screenshot.
- **`--seed` adds only intervals of today that are over**, so early in the morning today is empty. The figures depend on
  the time of day and the weekday; don't compare screenshots of different days pixel by pixel.
- **There is no system tray on the virtual display**, so the tray menu can't be tested.
- **`xdotool type` loses accents** in Java apps. `driver.py type` pastes such text instead, so don't call xdotool yourself.

## Troubleshooting

- **`Cannot create Linux GL context` and `Tray is not supported` in `app.log`**: normal, it draws in software.
- **`N match 'x'; add --role or --nth`**: the list below it shows the numbers for `--nth`.
- **`TimerViewModelTest` fails when run alone, but passes with all tests**: a race in the test. `failing to stop a
  running timer is reported` cancels the view model before it has parsed the last answer of `timew`.
- **`the app has ended`**: the end of `app.log` follows; run `start` again.
