---
paths:
  - "src/main/kotlin/com/timewgui/ui/**"
  - "src/main/kotlin/com/timewgui/Main.kt"
---

# UI

`DESIGN.md` is the authority on looks. What the code needs on top:

- Take colors from `LocalTimewColors.current`: every screen must work in all themes, light and dark.
- Look in `Controls.kt`, `Table.kt` and `TimewDialog.kt` before using a stock Material part, and in `Formatting.kt` before formatting a date or duration.
- No text in the code of a screen: `LocalTexts.current` has it, in all languages (`CLAUDE.md`).
- Add icons to `TimewIcons.kt` as paths. The `material-icons-extended` library takes up 36 MiB, and CI fails if the `.deb` is over 90 MiB.

## Check it in the running app

A UI change is done when you have looked at a screenshot of each affected screen, in light and dark if colors changed, and in German or French if texts or widths changed.

**Linux:** use the `run-timewgui` skill. It starts the app with its own time records, settings and tasks, clicks things by name and takes screenshots.

**macOS:** the skill doesn't run there. Use `make dev-feedback` with a throwaway database, then read `screenshots/latest.png`:

```bash
D=$(mktemp -d); mkdir -p "$D/data"; touch "$D/timewarrior.cfg"
TIMEWARRIORDB=$D make dev-feedback
```

This isolates only the time records. Settings and tasks are still the user's own, so don't change them. It needs the Screen Recording permission. The app may crash with a MetalRedrawer error on the first launch after a full rebuild; run it again.
