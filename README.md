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

## Use it with your AI

You can talk to an AI app such as Claude about your time, and it works with your entries and tasks in TimewGUI. Say, for example:

- “Recap my week.”
- “I stopped working 10 minutes ago.”
- “Add ‘Prepare the demo’ to my tasks.”

Turn it on in the installed app under **Settings → AI access**, which also shows how to connect your AI app. The AI can also change and delete entries and tasks. What it reads goes to the provider of that AI.

## Languages

TimewGUI is available in English, French, German, Spanish and Brazilian Portuguese. It uses your system's language, and you can choose another one under **Settings → Language**.

Found a wrong or odd translation? Use **Report a translation problem** on the same card, or edit the file of your language in [`src/main/kotlin/com/timewgui/domain/text`](src/main/kotlin/com/timewgui/domain/text) and open a pull request.

## Run from source

With JDK 21 and `timew` installed, run `make run` from the repository root. Use `make test` for unit tests and `make integration-test` to test against Timewarrior.
