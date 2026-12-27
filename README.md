# TimewGUI

TimewGUI is a desktop app for [Timewarrior](https://timewarrior.net/) on macOS, Linux and Windows. Track time with the app or the `timew` command line and see how your hours compare with your work schedule.

[Website](https://abuhamza.github.io/time-warriors/) · [Installation](https://abuhamza.github.io/time-warriors/#install) · [Download latest release](https://github.com/abuhamza/time-warriors/releases/latest)

<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/images/home-dark-1200.webp">
  <img src=".github/images/home-light-1200.webp" alt="TimewGUI Home showing a balance of −5h 10m, a missing workday and two gaps in today’s timeline.">
</picture>

## Getting started

TimewGUI requires Timewarrior (`timew` on your PATH). The Homebrew and apt installs include it.

In **Settings**, set your daily target and workdays, then enable **Overtime tracking** and choose a start date. On **Home**, select a day on the balance chart to see what you logged. Use **Fill** to add time you missed.

## Run from source

With JDK 21 and `timew` installed, run `make run` from the repository root. Use `make test` for unit tests and `make integration-test` to test against Timewarrior.
